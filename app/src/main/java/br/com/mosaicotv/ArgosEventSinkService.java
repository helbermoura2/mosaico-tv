package br.com.mosaicotv;

import android.app.Service;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Binder;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.Message;
import android.os.Messenger;
import android.os.RemoteException;
import android.util.Log;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HashMap;
import java.util.Map;

/**
 * Lado Mosaico da Fase 0: bound service exportado que recebe os eventos
 * do Argos TV (action {@link ArgosProtocol#ACTION}) por Messenger.
 *
 * O Argos continua o cérebro (fila, elegibilidade, anti-repetição,
 * narração); aqui só autenticamos, desenhamos e devolvemos os acks do
 * contrato (v1 + campos opcionais da Fase 1): HELLO/HELLO_ACK,
 * HEARTBEAT/HEARTBEAT_ACK com o estado
 * assistindo, SHOW_EVENT com ACK_RECEIVED/ACK_SHOWING/ACK_DONE,
 * HIDE_EVENT e BYE. Sem ack, o Argos assume no overlay dele.
 * Fila serial + tudo em L (2026-12-18, bit
 * CAPABILITY_SERIAL_ALL_L): ACK_RECEIVED = aceito/enfileirado
 * no host (não implica exibição imediata — com aviso na tela,
 * o novo espera a vez FIFO, sem teto e sem "replaced");
 * ACK_SHOWING só na exibição de verdade e ACK_DONE no fim do
 * tempo inteiro de cada um. Depois do RECEIVED, demora do
 * SHOWING não é falha nem motivo de overlay duplicado.
 * Rodada 2: EVENT_FRAME traz o frame de radar tardio do evento
 * atual (validado e decodificado aqui, repassado à MainActivity),
 * fire-and-forget, sem ack novo — frame inválido/atrasado some em
 * silêncio e o inset fica com o placeholder ou o frame bom.
 *
 * Autenticação por mensagem: os certificados dos dois APKs são
 * diferentes, então permissão signature não funciona entre eles. Cada
 * mensagem precisa vir do pacote do Argos TV com o fingerprint SHA-256
 * do certificado fixado em {@link ArgosProtocol}. Mensagem de qualquer
 * outro chamador é ignorada em silêncio (nem ack, nem erro).
 */
public final class ArgosEventSinkService extends Service {
    private static final String TAG = "ArgosEventSink";

    private final Messenger messenger = new Messenger(new Handler(
            Looper.getMainLooper(), this::handleMessage));

    @Override public IBinder onBind(Intent intent) {
        return messenger.getBinder();
    }

    private boolean handleMessage(Message message) {
        if (!isAuthorizedCaller(message)) return true;
        noteArgosContact();
        Messenger replyTo = message.replyTo;
        switch (message.what) {
            case ArgosProtocol.MSG_HELLO:
                // Respondemos a nossa versão/capacidades mesmo se o Argos
                // falar outra versão: quem decide compatibilidade é ele.
                // O bit da fila serial + tudo em L já vai nas
                // capacidades base (o host sempre enfileira e
                // recolhe, toggle local à parte). Bits da tarja,
                // do mapa e do radar oficiais só
                // quando o bridge real do core foi compilado neste
                // APK: capacidade anunciada é capacidade entregue,
                // senão o Argos manda campos da Fase 1/3 esperando a
                // peça oficial e recebe a reserva. Os bits sozinhos
                // não liberam modo: tudo em L é do host (toggle local à parte).
                int capabilities = ArgosProtocol.CAPABILITIES
                        | (ArgosTarjaAdapter.available()
                                ? ArgosProtocol.CAPABILITY_OFFICIAL_TARJA
                                        | ArgosProtocol
                                                .CAPABILITY_OFFICIAL_MAP
                                        | ArgosProtocol
                                                .CAPABILITY_RADAR_FRAME
                                        | ArgosProtocol
                                                .CAP_MAP_SEQUENCE
                                : 0);
                send(replyTo, ArgosProtocol.MSG_HELLO_ACK,
                        ArgosProtocol.VERSION, capabilities, null);
                break;
            case ArgosProtocol.MSG_HEARTBEAT: {
                // Beta211: em background (outro app na frente)
                // watching e false e o heartbeat responde 0 --
                // o Argos sabe que o L nao esta na tela e cobre
                // pelo overlay dele.
                boolean watching = isWatching();
                ArgosEventBridge.noteHeartbeat(watching);
                send(replyTo, ArgosProtocol.MSG_HEARTBEAT_ACK,
                        ArgosWatchingGate.heartbeatArg(watching),
                        0, null);
                break;
            }
            case ArgosProtocol.MSG_SHOW_EVENT:
                onShowEvent(message.getData(), replyTo);
                break;
            case ArgosProtocol.MSG_HIDE_EVENT: {
                String eventId = stringField(message.getData(), "eventId");
                ArgosEventBridge.Host host = ArgosEventBridge.host();
                boolean handled = host != null && host.argosHide(eventId);
                // Se o evento era o atual ou estava enfileirado,
                // a Activity já mandou o ACK_DONE hidden de cada
                // um; se não havia nada com esse id, este ack
                // fecha o pedido do mesmo jeito (HIDE é
                // idempotente).
                if (!handled && eventId != null && !eventId.isEmpty()) {
                    sendDone(replyTo, eventId, ArgosProtocol.REASON_HIDDEN);
                }
                break;
            }
            case ArgosProtocol.MSG_EVENT_FRAME:
                onEventFrame(message.getData());
                break;
            case ArgosProtocol.MSG_BYE: {
                ArgosEventBridge.Host host = ArgosEventBridge.host();
                if (host != null) host.argosHide(null);
                break;
            }
            default:
                break;
        }
        return true;
    }

    /**
     * Último contato autenticado, para a linha de status em
     * Configurações → Argos Orbis. Memória na hora; persistência
     * com throttle de 1 min (heartbeat não vira escrita em disco).
     */
    private void noteArgosContact() {
        long now = System.currentTimeMillis();
        ArgosEventBridge.noteContact(now);
        android.content.SharedPreferences prefs =
                getSharedPreferences("mosaico", MODE_PRIVATE);
        if (now - prefs.getLong(ArgosSettings.PREF_LAST_CONTACT_MS, 0L)
                >= 60_000L) {
            prefs.edit()
                    .putLong(ArgosSettings.PREF_LAST_CONTACT_MS, now)
                    .apply();
        }
    }

    private void onShowEvent(Bundle data, Messenger replyTo) {
        ArgosProtocol.Event event = ArgosProtocol.parseEvent(toMap(data));
        if (event == null) {
            ArgosEventBridge.noteShowResult("erro_parse");
            String eventId = stringField(data, "eventId");
            if (eventId != null && !eventId.trim().isEmpty()) {
                sendDone(replyTo, eventId.trim(), ArgosProtocol.REASON_ERROR);
            }
            return;
        }
        // Validade só na CHEGADA: aviso já vencido antes de
        // aceitar volta error e o Argos cobre pelo overlay.
        // Depois de aceito/enfileirado, expiresAt não vence
        // esperando a vez (fila serial) nem come o tempo em
        // tela, que conta da exibição confirmada.
        if (event.expired(System.currentTimeMillis())) {
            ArgosEventBridge.noteShowResult("expirado");
            sendDone(replyTo, event.eventId, ArgosProtocol.REASON_ERROR);
            return;
        }
        ArgosEventBridge.Host host = ArgosEventBridge.host();
        if (host == null || !host.argosWatching()) {
            ArgosEventBridge.noteShowResult(host == null ? "sem_host" : "not_watching");
            // Fora de fullscreen/mosaico OU fora de primeiro
            // plano (beta211: outro app na frente) o Argos
            // desenha o overlay dele sobre o app aberto --
            // nunca aceite para L invisivel.
            sendDone(replyTo, event.eventId, ArgosProtocol.REASON_NOT_WATCHING);
            return;
        }
        ArgosEventBridge.noteShowResult("aceito");
        // RECEIVED = aceito na fila serial do host. Com aviso
        // na tela, este espera a vez (FIFO, sem teto): o
        // SHOWING dele só vem na exibição de verdade e o DONE
        // no fim do tempo inteiro dele.
        send(replyTo, ArgosProtocol.MSG_ACK_RECEIVED, 0, 0,
                eventIdBundle(event.eventId));
        host.argosShow(event, replyTo);
    }

    /**
     * EVENT_FRAME (autenticação já rodou em handleMessage): valida
     * o Bundle no protocolo (meta saneado, mime/dimensões/bytes nos
     * tetos), decodifica com bounds antes de alocar o Bitmap e
     * repassa à MainActivity, que só aceita o eventId do evento
     * atual. Sem host, recicla aqui. Nenhum ack: é fire-and-forget
     * e o Argos não espera resposta para seguir a fila dele.
     */
    private void onEventFrame(Bundle data) {
        ArgosProtocol.EventFrame frame =
                ArgosProtocol.parseEventFrame(toMap(data));
        if (frame == null) return;
        // Gate honesto da base satelite antes de decodificar:
        // frame unico e o mais novo da sequencia julgados contra
        // agora (idade ate 35 min); frames antigos da sequencia,
        // pela base contemporanea do proprio at. Base velha nao
        // entra com rotulo SATELITE + RADAR nem como radar puro.
        long now = System.currentTimeMillis();
        boolean satelliteOk = !frame.isSequenceFrame()
                || frame.frameIndex == frame.frameCount - 1
                ? frame.meta.satelliteFreshAt(now)
                : frame.meta.satelliteContemporaneous();
        if (!satelliteOk) return;
        Bitmap bitmap = decodeFrame(frame);
        if (bitmap == null) return;
        ArgosEventBridge.Host host = ArgosEventBridge.host();
        if (host == null) {
            bitmap.recycle();
            return;
        }
        if (frame.isSequenceFrame()) {
            host.argosEventSequenceFrame(frame.eventId, bitmap,
                    frame.meta, frame.frameIndex, frame.frameCount,
                    frame.sequenceId);
        } else {
            host.argosEventFrame(frame.eventId, bitmap, frame.meta);
        }
    }

    /**
     * Decode em duas passagens: bounds primeiro (dimensões reais
     * dentro do teto e conferindo com as declaradas, mime real na
     * whitelist), só então o Bitmap. Imagem gigante disfarçada de
     * pequena morre nos bounds, sem alocar nada.
     */
    private static Bitmap decodeFrame(ArgosProtocol.EventFrame frame) {
        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        BitmapFactory.decodeByteArray(frame.bytes, 0,
                frame.bytes.length, bounds);
        if (bounds.outWidth < 1 || bounds.outHeight < 1
                || bounds.outWidth > ArgosProtocol.MAX_FRAME_DIMENSION
                || bounds.outHeight > ArgosProtocol.MAX_FRAME_DIMENSION
                || bounds.outWidth != frame.width
                || bounds.outHeight != frame.height
                || bounds.outMimeType == null
                || !bounds.outMimeType.equalsIgnoreCase(frame.mime)) {
            return null;
        }
        // Sequencia animada decodifica em ate 512 px por dimensao
        // (Fire Stick 2 GB: 6 frames de ~1 MiB, nao 6 de 4 MiB);
        // frame unico legado mantem a dimensao declarada.
        BitmapFactory.Options options = new BitmapFactory.Options();
        if (frame.isSequenceFrame()) {
            int sample = 1;
            int cap = ArgosProtocol.MAX_SEQUENCE_FRAME_DIMENSION;
            while ((frame.width + sample - 1) / sample > cap
                    || (frame.height + sample - 1) / sample > cap) {
                sample *= 2;
            }
            options.inSampleSize = sample;
        }
        Bitmap bitmap = BitmapFactory.decodeByteArray(
                frame.bytes, 0, frame.bytes.length, options);
        if (bitmap == null
                || (!frame.isSequenceFrame()
                        && (bitmap.getWidth() != frame.width
                                || bitmap.getHeight() != frame.height))
                || (frame.isSequenceFrame()
                        && (bitmap.getWidth()
                                        > ArgosProtocol
                                                .MAX_SEQUENCE_FRAME_DIMENSION
                                || bitmap.getHeight()
                                        > ArgosProtocol
                                                .MAX_SEQUENCE_FRAME_DIMENSION))) {
            if (bitmap != null) bitmap.recycle();
            return null;
        }
        return bitmap;
    }

    private boolean isWatching() {
        ArgosEventBridge.Host host = ArgosEventBridge.host();
        return host != null && host.argosWatching();
    }

    /**
     * UID do chamador: no Messenger, quem entrega é a fila do Handler,
     * então Binder.getCallingUid() aqui já seria o nosso próprio UID. O
     * UID real de quem enviou vem em Message.sendingUid, preenchido pelo
     * IMessenger na transação; getCallingUid fica só como reserva.
     */
    private boolean isAuthorizedCaller(Message message) {
        int uid = message.sendingUid > 0
                ? message.sendingUid : Binder.getCallingUid();
        PackageManager packages = getPackageManager();
        String[] callerPackages = packages.getPackagesForUid(uid);
        String fingerprint = null;
        if (callerPackages != null) {
            for (String candidate : callerPackages) {
                if (ArgosProtocol.ARGOS_PACKAGE.equals(candidate)) {
                    fingerprint = certSha256(packages, candidate);
                    break;
                }
            }
        }
        boolean authorized = ArgosProtocol.isAuthorized(callerPackages, fingerprint);
        if (!authorized) {
            Log.w(TAG, "mensagem ignorada: chamador não é o Argos TV autenticado");
        }
        return authorized;
    }

    /** SHA-256 (hex minúsculo) do certificado de assinatura do pacote. */
    private static String certSha256(PackageManager packages, String packageName) {
        try {
            Signature[] signatures;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                PackageInfo info = packages.getPackageInfo(packageName,
                        PackageManager.GET_SIGNING_CERTIFICATES);
                if (info.signingInfo == null) return null;
                signatures = info.signingInfo.hasMultipleSigners()
                        ? info.signingInfo.getApkContentsSigners()
                        : info.signingInfo.getSigningCertificateHistory();
            } else {
                PackageInfo info = packages.getPackageInfo(packageName,
                        PackageManager.GET_SIGNATURES);
                signatures = info.signatures;
            }
            if (signatures == null || signatures.length == 0) return null;
            // Um único certificado esperado; se houver vários, qualquer
            // um que confira com o fixado autentica (rotação futura).
            for (Signature signature : signatures) {
                String hex = sha256Hex(signature.toByteArray());
                if (ArgosProtocol.ARGOS_CERT_SHA256.equals(hex)) return hex;
            }
            return sha256Hex(signatures[0].toByteArray());
        } catch (PackageManager.NameNotFoundException | NoSuchAlgorithmException e) {
            return null;
        }
    }

    private static String sha256Hex(byte[] bytes) throws NoSuchAlgorithmException {
        byte[] digest = MessageDigest.getInstance("SHA-256").digest(bytes);
        StringBuilder hex = new StringBuilder(digest.length * 2);
        for (byte value : digest) {
            hex.append(Character.forDigit((value >> 4) & 0xF, 16));
            hex.append(Character.forDigit(value & 0xF, 16));
        }
        return hex.toString();
    }

    static void sendDone(Messenger replyTo, String eventId, String reason) {
        Bundle data = eventIdBundle(eventId);
        data.putString("reason", reason);
        send(replyTo, ArgosProtocol.MSG_ACK_DONE, 0, 0, data);
    }

    static void sendShowing(Messenger replyTo, String eventId) {
        send(replyTo, ArgosProtocol.MSG_ACK_SHOWING, 0, 0, eventIdBundle(eventId));
    }

    private static Bundle eventIdBundle(String eventId) {
        Bundle data = new Bundle();
        data.putString("eventId", eventId);
        return data;
    }

    private static void send(Messenger replyTo, int what, int arg1, int arg2,
                             Bundle data) {
        if (replyTo == null) return;
        Message message = Message.obtain(null, what, arg1, arg2);
        if (data != null) message.setData(data);
        try {
            replyTo.send(message);
        } catch (RemoteException gone) {
            // Argos morreu no meio do evento; o heartbeat/TTL dele e o
            // fim do tempo aqui fecham o ciclo sem travar a tela.
            Log.w(TAG, "ack não entregue (Argos indisponível): what=" + what);
        }
    }

    private static Map<String, Object> toMap(Bundle data) {
        if (data == null) return null;
        Map<String, Object> fields = new HashMap<>();
        for (String key : data.keySet()) fields.put(key, data.get(key));
        return fields;
    }

    private static String stringField(Bundle data, String key) {
        if (data == null) return null;
        Object value = data.get(key);
        return value instanceof String ? (String) value : null;
    }
}
