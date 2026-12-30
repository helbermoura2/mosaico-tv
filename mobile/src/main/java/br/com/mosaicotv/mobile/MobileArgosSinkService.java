package br.com.mosaicotv.mobile;

import android.app.Service;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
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
 * Recebe os avisos do app Argos Orbis do celular, do mesmo jeito que o
 * ArgosEventSinkService do Mosaico TV recebe do Argos TV: bind
 * explícito na ACTION de MobileArgosProtocol, Messenger, e CADA
 * mensagem autenticada por pacote + SHA-256 do certificado do
 * remetente (Message.sendingUid). Mensagem de qualquer outro app é
 * ignorada em silêncio.
 */
public final class MobileArgosSinkService extends Service {
    private static final String TAG = "MosaicoMobileArgos";

    private final Messenger messenger =
            new Messenger(new Handler(Looper.getMainLooper(), this::onMessage));

    @Override public IBinder onBind(Intent intent) {
        if (intent == null || !MobileArgosProtocol.ACTION.equals(intent.getAction())) {
            return null;
        }
        return messenger.getBinder();
    }

    private boolean onMessage(Message message) {
        if (!isAuthorizedCaller(message)) return true;
        MobileArgosBridge.noteContact(System.currentTimeMillis());
        Messenger replyTo = message.replyTo;
        MobileArgosBridge.Host host = MobileArgosBridge.host();
        switch (message.what) {
            case MobileArgosProtocol.MSG_HELLO:
                send(replyTo, MobileArgosProtocol.MSG_HELLO_ACK, MobileArgosProtocol.VERSION,
                        MobileArgosProtocol.capabilities(MobileArgosTarjaBridge.available()),
                        null);
                break;
            case MobileArgosProtocol.MSG_HEARTBEAT:
                send(replyTo, MobileArgosProtocol.MSG_HEARTBEAT_ACK, host != null ? 1 : 0, 0, null);
                break;
            case MobileArgosProtocol.MSG_SHOW_EVENT:
                onShowEvent(message.getData(), replyTo, host);
                break;
            case MobileArgosProtocol.MSG_HIDE_EVENT: {
                Bundle data = message.getData();
                String eventId = data == null ? null : data.getString("eventId");
                boolean handled = host != null && host.argosHide(eventId);
                if (!handled && eventId != null && !eventId.isEmpty()) {
                    sendDone(replyTo, eventId, MobileArgosProtocol.REASON_HIDDEN);
                }
                break;
            }
            case MobileArgosProtocol.MSG_BYE:
                break;
            default:
                break;
        }
        return true;
    }

    private void onShowEvent(Bundle data, Messenger replyTo, MobileArgosBridge.Host host) {
        MobileArgosEvent event = MobileArgosProtocol.parseEvent(toMap(data));
        if (event == null) {
            String eventId = data == null ? null : data.getString("eventId");
            if (eventId != null && !eventId.trim().isEmpty()) {
                sendDone(replyTo, eventId.trim(), MobileArgosProtocol.REASON_ERROR);
            }
            return;
        }
        sendEvent(replyTo, MobileArgosProtocol.MSG_ACK_RECEIVED, event.id, null);
        if (host == null) {
            sendDone(replyTo, event.id, MobileArgosProtocol.REASON_NOT_WATCHING);
            return;
        }
        MobileArgosBridge.ShowResult result = host.argosShow(event,
                (eventId, reason) -> sendDone(replyTo, eventId, reason));
        switch (result) {
            case SHOWING:
                sendEvent(replyTo, MobileArgosProtocol.MSG_ACK_SHOWING, event.id, null);
                break;
            case QUEUED:
                // Na fila serial: ACK_DONE chega quando ele aparecer e
                // terminar; nada de dizer que já está na tela.
                break;
            case DUPLICATE:
                sendDone(replyTo, event.id, MobileArgosProtocol.REASON_DUPLICATE);
                break;
            default:
                sendDone(replyTo, event.id, MobileArgosProtocol.REASON_NOT_WATCHING);
                break;
        }
    }

    private static Map<String, Object> toMap(Bundle data) {
        Map<String, Object> out = new HashMap<>();
        if (data == null) return out;
        for (String key : data.keySet()) {
            Object value = data.get(key);
            if (value instanceof String[]) {
                out.put(key, java.util.Arrays.asList((String[]) value));
            } else {
                out.put(key, value);
            }
        }
        return out;
    }

    private void sendDone(Messenger replyTo, String eventId, String reason) {
        sendEvent(replyTo, MobileArgosProtocol.MSG_ACK_DONE, eventId, reason);
    }

    private void sendEvent(Messenger replyTo, int what, String eventId, String reason) {
        Bundle data = new Bundle();
        data.putString("eventId", eventId);
        if (reason != null) data.putString("reason", reason);
        send(replyTo, what, 0, 0, data);
    }

    private void send(Messenger replyTo, int what, int arg1, int arg2, Bundle data) {
        if (replyTo == null) return;
        Message reply = Message.obtain(null, what, arg1, arg2);
        if (data != null) reply.setData(data);
        try {
            replyTo.send(reply);
        } catch (RemoteException ignored) {
            // Argos foi embora; ele mesmo reconecta.
        }
    }

    /**
     * UID real de quem enviou: no Messenger, Binder.getCallingUid()
     * aqui já seria o nosso; o do remetente vem em Message.sendingUid.
     */
    private boolean isAuthorizedCaller(Message message) {
        int uid = message.sendingUid > 0 ? message.sendingUid : Binder.getCallingUid();
        PackageManager packages = getPackageManager();
        String[] callerPackages = packages.getPackagesForUid(uid);
        String fingerprint = null;
        if (callerPackages != null) {
            for (String candidate : callerPackages) {
                if (MobileArgosProtocol.isArgosPackage(candidate)) {
                    fingerprint = certSha256(packages, candidate);
                    break;
                }
            }
        }
        boolean authorized = MobileArgosProtocol.isAuthorized(callerPackages, fingerprint);
        if (!authorized) {
            Log.w(TAG, "mensagem ignorada: chamador não é o Argos celular autenticado");
        }
        return authorized;
    }

    @SuppressWarnings("deprecation")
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
            for (Signature signature : signatures) {
                String hex = sha256Hex(signature.toByteArray());
                if (MobileArgosProtocol.ARGOS_CERT_SHA256.equals(hex)) return hex;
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
            hex.append(String.format(java.util.Locale.ROOT, "%02x", value & 0xff));
        }
        return hex.toString();
    }
}