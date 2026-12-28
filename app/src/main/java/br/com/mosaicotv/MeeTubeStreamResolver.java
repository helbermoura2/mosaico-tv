package br.com.mosaicotv;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.security.MessageDigest;

/**
 * Resolução da live fora da página do MeeTube (beta128, Fase 1 da
 * análise do motor): o mesmo caminho de visitante que a página
 * usa — visitorData de sw.js_data, InnerTube player com cliente
 * VISIONOS e IOS_PRODUCER só para o que o VISIONOS recusa como
 * indisponível — lido em Java. Devolve os formatos live
 * (targetDurationSec) com URL direta; quem toca é o motor
 * nativo vendorizado (NativeVideo em modo host), sem abrir o
 * aplicativo/página do MeeTube. Sem conta, sem SABR, sem token:
 * visitante, como a página faz sem login. O manifesto HLS da
 * mesma live viaja junto (beta136): se os formatos numerados
 * não entregarem quadro no aparelho, o motor tenta pelo HLS,
 * na borda da live — nunca player oficial, nunca tela morta.
 *
 * Beta138 (foto do Helber na beta137: "playability
 * LOGIN_REQUIRED · tentativa 5" em tela preta): a rotação de
 * quatro clientes martelava a rota de visitante, trocava o
 * visitorData a cada tentativa fresca, descartava o motivo da
 * recusa no parse e mostrava só o erro do último cliente — o
 * IOS, que recusa visitante mesmo em rede limpa. Agora a
 * disciplina é a do streams.ts do próprio MeeTube: motivo
 * preservado e classificado, anti-robô com uma única nova
 * tentativa de visitorData novo e depois freio compartilhado
 * entre todas as superfícies e persistido entre aberturas do
 * app (10 min dobrando até 60 min, uma sondagem ao fim da
 * espera, três passagens seguidas esquecem), visitorData
 * guardado por uma semana, falha recente da mesma live
 * compartilhada entre superfícies em vez de cada uma perguntar
 * de novo, e diagnóstico agregado de cada cliente perguntado.
 *
 * Beta150 (foto do Helber na beta149: Gaules preso em
 * "Carregando...", C5N no freio já em 19 min): pedido fresco
 * de uma quadra apagava o cache e a falha compartilhada e
 * perguntava na hora, sem espaçamento — quadras irmãs e
 * prévias viravam rajada contra o visitante, e o freio
 * dobrava a cada sondagem. Agora o cache é compartilhado
 * de verdade (endereço jovem não é reperguntado), a falha
 * recente vale contra pedido fresco, pergunta ao visitante
 * tem espaçamento global entre superfícies, pedido fresco
 * com o freio ligado não apaga o cache que ainda pode
 * tocar, e o freio é fixo de 10 min sem escalar.
 */
final class MeeTubeStreamResolver {
    static final class Format {
        int itag;
        String url = "";
        String mime = "";
        int width;
        int height;
        int fps;
        int bitrate;
        long length;
        double duration;
        long[] init;
        long[] index;
        String lmt = "";
        String xtags = "";
        String track = "";
        boolean drc;
        int channels;

        boolean video() { return mime.startsWith("video/"); }
        boolean avc() { return mime.contains("avc1"); }
        boolean vp9() { return mime.contains("vp09") || mime.contains("vp9"); }
        boolean av1() { return mime.contains("av01"); }
        boolean aac() { return mime.contains("mp4a"); }
        boolean opus() { return mime.contains("opus"); }
    }

    static final class Resolved {
        final List<Format> videos = new ArrayList<>();
        final List<Format> audios = new ArrayList<>();
        double segment;
        double dvr;
        String hls = "";
        long at;
        /** Segmento numerado recusado e HLS provado: a carga vai
         * pelo manifesto, sem repetir a rota morta. */
        boolean hlsOnly;
        String client = "";
    }

    static final class LiveEnded extends Exception {
        LiveEnded(String message) { super(message); }
    }

    /** Recusa do player com status e motivo preservados: é o
     * motivo que separa anti-robô de idade/membros dentro do
     * mesmo LOGIN_REQUIRED. */
    static class Playability extends Exception {
        final String status;
        final String reasonText;

        Playability(String status, String reasonText) {
            super(messageOf(status, reasonText));
            this.status = status == null ? "" : status;
            this.reasonText = reasonText == null ? "" : reasonText;
        }

        boolean botCheck() {
            return MeeTubeChannelRoute.isBotCheck(status, reasonText);
        }

        boolean loginRequired() {
            return MeeTubeChannelRoute.isLoginRequired(status);
        }

        private static String messageOf(String status, String reason) {
            if (MeeTubeChannelRoute.isBotCheck(status, reason))
                return "YouTube pediu login (verificação anti-robô)";
            if ("LOGIN_REQUIRED".equals(status))
                return "YouTube pediu login para esta live";
            if ("LIVE_STREAM_OFFLINE".equals(status))
                return "live ainda não começou";
            if ("UNPLAYABLE".equals(status))
                return "live indisponível para visitante";
            return "playability " + status;
        }
    }

    /** Anti-robô com o freio ligado: nenhuma superfície pergunta
     * de novo até a espera acabar. */
    static final class BotCheck extends Playability {
        final long remainingMs;

        BotCheck(long remainingMs) {
            super("LOGIN_REQUIRED",
                    "Sign in to confirm you're not a bot");
            this.remainingMs = remainingMs;
        }
    }

    // Chaves do estado persistido (SharedPreferences "mosaico",
    // gravadas pelo MeeTubeEnginePlayer/MainActivity): visitorData
    // de uma semana e o freio anti-robô sobrevivem ao fechamento
    // do app, como no streams.ts da página.
    static final String PREF_VISITOR = "meetubeVisitor";
    static final String PREF_VISITOR_AT = "meetubeVisitorAt";
    static final String PREF_BOT_AT = "meetubeBotAt";
    static final String PREF_BOT_WAIT = "meetubeBotWait";
    static final String PREF_BOT_PASSED = "meetubeBotPassed";
    static final String PREF_TOKEN = "meetubeAuthToken";
    static final String PREF_TOKEN_ENDS = "meetubeAuthTokenEnds";
    static final String PREF_REFRESH = "meetubeAuthRefresh";
    static final String PREF_CHANNEL = "meetubeAuthChannel";
    static final String PREF_CLIENT = "meetubeAuthClient";
    private static volatile boolean persistedLoaded;
    /** Beta188: token capturado da pagina real do MeeTube e
     * guardado nas prefs privadas do app (mesmo lugar seguro
     * do localStorage da pagina), para o motor autenticar
     * sem abrir pagina nem WebView oculta. Nunca logado. */
    static void loadPersistedToken(android.content.SharedPreferences prefs){
        if(persistedLoaded||prefs==null)return;
        persistedLoaded=true;
        setAuthToken(prefs.getString(PREF_TOKEN,""),
                prefs.getLong(PREF_TOKEN_ENDS,0),
                prefs.getString(PREF_REFRESH,""),
                prefs.getString(PREF_CHANNEL,""));
        authClientIdName=prefs.getInt(PREF_CLIENT,0);
    }
    static void persistToken(android.content.SharedPreferences prefs){
        if(prefs==null||(authToken.isEmpty()&&authRefresh.isEmpty()))return;
        prefs.edit().putString(PREF_TOKEN,authToken)
                .putLong(PREF_TOKEN_ENDS,authTokenEnds)
                .putString(PREF_REFRESH,authRefresh)
                .putString(PREF_CHANNEL,authChannel)
                .putInt(PREF_CLIENT,authClientIdName).apply();
    }

    private static final Pattern VISITOR =
            Pattern.compile("\"(Cg[A-Za-z0-9_%-]{20,})\"");
    /* Beta182: cache maior (30 -> 90 min) para pedir menos ao
     * visitante e nao acordar o anti-robo; endereco recusado
     * continua nunca voltando pelo cache (beta151). */
    static final long CACHE_MS = 90 * 60 * 1000L;
    /** Última pergunta ao visitante, de qualquer superfície:
     * o espaçamento é global, não por quadra. */
    private static volatile long lastGuestAskAt;
    private static final Map<String, Resolved> CACHE =
            new ConcurrentHashMap<>();
    private static final Map<String, Failure> FAILURES =
            new ConcurrentHashMap<>();
    private static final Object STATE_LOCK = new Object();
    private static volatile String visitorId = "";
    private static volatile long visitorAt;
    private static volatile long botAt;
    private static volatile long botWait;
    private static volatile int botPassed;
    private static volatile String authCookie="";
    /* Beta187: login do MeeTube e OAuth de TV por codigo: token no
     * localStorage da origem youtube.com, sem cookie SAPISID (beta186
     * nunca autenticou). Ponte le o token; motor pergunta como
     * TVHTML5 com Bearer, igual a pagina (authHeaders do app.js). */
    private static volatile String authToken="";
    private static volatile long authTokenEnds;
    private static volatile String authRefresh="";
    private static volatile String authChannel="";
    private static volatile int authClientIdName;
    private static volatile Runnable tokenCapturedListener;
    static void setTokenCapturedListener(Runnable r){tokenCapturedListener=r;}
    static int authClientIdName(){return authClientIdName;}

    private static final class Failure {
        final Exception error;
        final long at;

        Failure(Exception error, long at) {
            this.error = error;
            this.at = at;
        }
    }

    private MeeTubeStreamResolver() {}

    /** Estado persistido lido na abertura: só preenche o que a
     * memória ainda não tem mais novo. */
    static void initState(String visitor, long visitorAtMs,
                          long botAtMs, long botWaitMs, int passed) {
        synchronized (STATE_LOCK) {
            if (visitor != null && !visitor.isEmpty()
                    && visitorAtMs > visitorAt) {
                visitorId = visitor;
                visitorAt = visitorAtMs;
            }
            if (botAtMs > botAt) {
                botAt = botAtMs;
                // Freio antigo escalado (20/40/60 min) não
                // segura além do teto atual (beta150).
                botWait = MeeTubeChannelRoute
                        .clampBotWaitMs(botWaitMs);
                botPassed = Math.max(0, passed);
            }
        }
    }

    static void setAuthCookie(String c){authCookie=c==null?"":c.trim();}
    static void setAuthToken(String token,long endsMs,String refresh,String channel){
        if(token!=null&&!token.trim().isEmpty()){authToken=token.trim();authTokenEnds=endsMs;}else{authToken="";authTokenEnds=0;if(refresh==null||refresh.isEmpty())authRefresh="";}
        if(refresh!=null&&!refresh.isEmpty())authRefresh=refresh.trim();
        authChannel=channel==null?"":channel.trim();
    }
    static boolean tokenValid(long nowMs){return !authToken.isEmpty()&&authTokenEnds>nowMs+60000;}
    /** Beta188: Bearer do login so no cliente TVHTML5 (7).
     * Nos visitantes ele envenenava a reserva: TVHTML5
     * recusado caia no VISIONOS/IOS com o mesmo Bearer e
     * tudo voltava LOGIN_REQUIRED, canal nenhum carregava. */
    static boolean bearerFor(String clientName,long nowMs){
        return "7".equals(clientName)&&tokenValid(nowMs);
    }
    /* Beta189: autenticado e so token valido. Cookie da pagina
     * envenenava o visitante (Cookie+SAPISIDHASH em cliente
     * VISIONOS/IOS voltava LOGIN_REQUIRED e nada carregava). */
    static boolean authenticated(){return tokenValid(System.currentTimeMillis());}
    /** Beta190: refresh guardado tambem fura o freio na tela:
     * o resolve renova antes de perguntar; sem isso token
     * vencido + freio ligado nunca chegava ao refresh. */
    static boolean authAvailable(){return authenticated()||!authRefresh.isEmpty();}
    private static void onAuthReady(){
        synchronized(STATE_LOCK){botAt=0;botWait=0;botPassed=0;}
        FAILURES.clear();
        Runnable r=tokenCapturedListener; if(r!=null)r.run();
    }
    /** Parse das chaves leanback (testavel): cached-access-tokens
     * pode vir com .data ou plano; last-identity-used traz refresh
     * e canal de marca. Nunca loga valor. */
    static boolean parseTokens(String cachedJson,String lastJson){
        try{
            JSONObject last=lastJson==null||lastJson.isEmpty()||"null".equals(lastJson)?null:new JSONObject(lastJson);
            if(last!=null&&last.optJSONObject("data")!=null)last=last.optJSONObject("data");
            String refresh="",channel="",owner="",effective="";
            if(last!=null){
                JSONObject cred=last.optJSONObject("identityCredentials");
                if(cred!=null){refresh=cred.optString("refreshToken");authClientIdName=cred.optInt("clientIdName",0);}
                owner=last.optString("ownerObfuscatedGaiaId");
                effective=last.optString("effectiveObfuscatedGaiaId");
                if(!effective.isEmpty()&&!effective.equals(owner))channel=effective;
            }
            String best="";long bestEnds=0;
            if(cachedJson!=null&&!cachedJson.isEmpty()&&!"null".equals(cachedJson)){
                JSONObject root=new JSONObject(cachedJson);
                JSONObject data=root.optJSONObject("data");
                JSONObject map=data!=null?data:root;
                java.util.Iterator<String> keys=map.keys();
                while(keys.hasNext()){
                    JSONObject e=map.optJSONObject(keys.next());
                    if(e==null)continue;
                    String tok=e.optString("accessToken");
                    long ends=e.optLong("accessTokenServerExpiration",e.optLong("accessTokenDiscountedExpiration",0));
                    JSONObject id=e.optJSONObject("identity");
                    if(id!=null&&!owner.isEmpty()&&!owner.equals(id.optString("ownerObfuscatedGaiaId")))continue;
                    if(!tok.isEmpty()&&ends>bestEnds){best=tok;bestEnds=ends;}
                }
            }
            if(best.isEmpty()&&refresh.isEmpty())return false;
            boolean wasAvailable=authAvailable();
            boolean refreshChanged=!refresh.isEmpty()
                    &&!refresh.equals(authRefresh);
            setAuthToken(best,bestEnds,refresh,channel);
            if(refreshChanged)lastRefreshTryMs=0;
            // Beta193 (foto T13 9:35): refresh capturado com
            // access vencido tambem acorda quem espera: o
            // resolve renova antes do freio. Antes so token
            // valido disparava, e a quadra contava o freio
            // inteiro mesmo logada.
            if(!wasAvailable&&authAvailable())onAuthReady();
            return true;
        }catch(Exception e){return false;}
    }
    /** Cliente OAuth da pagina /tv (mesma leitura do app.js). */
    static String[] oauthClientOf(String html){return oauthClientOf(html,0);}
    static String[] oauthClientOf(String html,int clientIdName){
        if(html==null)return null;
        // Beta193: igual ao clientPick da pagina: varre TODAS
        // as ocorrencias de .clientIdName===1, nao so a
        // primeira (a primeira pode ser de outro trecho e o
        // refresh morria sem cliente OAuth).
        for(int idx=html.indexOf(".clientIdName===1&&(");idx>=0;
                idx=html.indexOf(".clientIdName===1&&(",idx+1)){
            int from=Math.max(0,idx-120);
            Matcher m=Pattern.compile("([\\w$]+)=([\\w$]+);[\\w$]+\\.clientIdName===1&&\\(\\1=([\\w$]+)\\)")
                .matcher(html.substring(from,
                        Math.min(html.length(),idx+160)));
            // A janela comeca antes da ocorrencia: sem ancorar,
            // o find() relia a PRIMEIRA ocorrencia (isca) em
            // todas as voltas e a segunda, a real, nunca era
            // examinada (oauthClientSecondOccurrence).
            while(m.find()){
                if(from+m.start()+m.group().indexOf(
                        ".clientIdName")!=idx)continue;
                String var=(clientIdName==1?m.group(3):m.group(2))
                        .replace("$","\\$");
                Matcher c=Pattern.compile("[,;\\s]"+var
                        +"=\\{clientId:\"([^\"]+)\",[\\w$]+:\"([^\"]+)\"\\}")
                        .matcher(html);
                if(c.find())return new String[]{c.group(1),c.group(2)};
                break;
            }
        }
        return null;
    }
    /** Contexto real da pagina /tv (INNERTUBE_CONTEXT +
     * apiKey), igual ao tvPage() do app.js: o ask TVHTML5
     * sintetico (versao fixa, visitor do visitante, sem
     * chave) era recusado mesmo logado e caia no visitante
     * anti-robo (foto T13 beta192). Testavel sem rede. */
    static String[] parseTvContext(String html){
        if(html==null)return null;
        int at=html.indexOf("\"INNERTUBE_CONTEXT\":");
        if(at<0)return null;
        int start=html.indexOf('{',at);
        if(start<0)return null;
        int depth=0;boolean inStr=false,esc=false;
        for(int i=start;i<html.length();i++){
            char ch=html.charAt(i);
            if(inStr){
                if(esc)esc=false;
                else if(ch=='\\')esc=true;
                else if(ch=='"')inStr=false;
            }else if(ch=='"')inStr=true;
            else if(ch=='{')depth++;
            else if(ch=='}'&&--depth==0){
                Matcher k=Pattern.compile(
                    "\"INNERTUBE_API_KEY\":\"([^\"]+)\"")
                    .matcher(html);
                if(!k.find())return null;
                return new String[]{html.substring(start,i+1),
                        k.group(1)};
            }
        }
        return null;
    }
    private static volatile String[] tvContextCache;
    private static volatile long tvContextAt;
    private static String[] tvContext(){
        long now=System.currentTimeMillis();
        if(tvContextCache!=null&&now-tvContextAt<86400000L)
            return tvContextCache;
        try{
            String[] parsed=parseTvContext(
                    get("https://www.youtube.com/tv",agentOf(2)));
            if(parsed!=null){tvContextCache=parsed;tvContextAt=now;}
            return parsed;
        }catch(Exception e){return tvContextCache;}
    }
    /** Renova o access token pelo refresh (endpoint da pagina). */
    private static volatile long lastRefreshTryMs;
    private static volatile long refreshWaitMs=60000L;
    private static boolean refreshAuthToken(){
        return refreshAuthToken(false);
    }
    private static boolean refreshAuthToken(boolean force){
        if(authRefresh.isEmpty())return false;
        long nowMs=System.currentTimeMillis();
        // Beta193: espera da pagina (renewWait): falha comum
        // tenta de novo em 60 s, nao fica 5 min travado.
        if(!force&&nowMs-lastRefreshTryMs<refreshWaitMs)
            return false;
        lastRefreshTryMs=nowMs;
        try{
            String html=get("https://www.youtube.com/tv",agentOf(2));
            String[] client=oauthClientOf(html,authClientIdName);
            if(client==null)return false;
            JSONObject body=new JSONObject().put("client_id",client[0]).put("client_secret",client[1])
                .put("refresh_token",authRefresh).put("grant_type","refresh_token");
            HttpURLConnection conn=(HttpURLConnection)new URL("https://www.youtube.com/o/oauth2/token").openConnection();
            conn.setConnectTimeout(10000);conn.setReadTimeout(15000);conn.setRequestMethod("POST");conn.setDoOutput(true);
            conn.setRequestProperty("Content-Type","application/json");conn.setRequestProperty("User-Agent",agentOf(2));
            try(OutputStream out=conn.getOutputStream()){out.write(body.toString().getBytes(StandardCharsets.UTF_8));}
            int code=conn.getResponseCode();
            java.io.InputStream in=code>=200&&code<300
                    ?conn.getInputStream():conn.getErrorStream();
            StringBuilder sb=new StringBuilder();
            if(in!=null)try(BufferedReader r=new BufferedReader(
                    new InputStreamReader(in,
                            StandardCharsets.UTF_8))){
                String line;while((line=r.readLine())!=null)
                    sb.append(line);
            }
            JSONObject reply=new JSONObject(sb.toString());
            String tok=reply.optString("access_token");
            if(tok.isEmpty()){
                // invalid_grant: refresh morto, so login novo;
                // nao martela (pagina: espera infinita).
                boolean dead=code==400
                        &&"invalid_grant".equals(
                                reply.optString("error"));
                refreshWaitMs=dead?1800000L:60000L;
                // Beta195: refresh morto nao finge login
                // para sempre (authAvailable eterno prendia
                // T13/TN no loop motor->emergencia sem
                // quadro). Limpa: rota oficial/espera
                // honesta assume, login novo recaptura.
                if(dead){authRefresh="";authToken="";
                    authTokenEnds=0;}
                return false;
            }
            refreshWaitMs=60000L;
            setAuthToken(tok,System.currentTimeMillis()+reply.optLong("expires_in",3600)*1000L,authRefresh,authChannel);
            onAuthReady();
            return true;
        }catch(Exception e){return false;}
    }
    static String cookieValue(String cookie,String name){if(cookie==null)return null;for(String part:cookie.split(";")){String t=part.trim();int i=t.indexOf('=');if(i>0&&t.substring(0,i).equals(name))return t.substring(i+1);}return null;}
    static String sapisidHash(String cookie,long ts)throws Exception{String sap=cookieValue(cookie,"SAPISID");if(sap==null)sap=cookieValue(cookie,"__Secure-3PAPISID");if(sap==null)return null;String input=ts+" "+sap+" https://www.youtube.com";byte[] d=MessageDigest.getInstance("SHA-1").digest(input.getBytes(StandardCharsets.UTF_8));StringBuilder h=new StringBuilder();for(byte b:d)h.append(String.format("%02x",b));return "SAPISIDHASH "+ts+"_"+h;}
    static String visitorId() { return visitorId; }
    static long visitorAt() { return visitorAt; }
    static long botAt() { return botAt; }
    static long botWait() { return botWait; }
    static int botPassed() { return botPassed; }

    static long botRemainingMs(long nowMs) {
        return MeeTubeChannelRoute.botWaitRemainingMs(
                botAt, botWait, nowMs);
    }

    private static boolean botKnown() {
        return botAt > 0 && (botWait > 0 || botPassed > 0);
    }

    private static BotCheck recordBotRefusal() {
        long now = System.currentTimeMillis();
        synchronized (STATE_LOCK) {
            botWait = MeeTubeChannelRoute.nextBotWaitMs(
                    botWait, botPassed);
            botAt = now;
            botPassed = 0;
            return new BotCheck(botWait);
        }
    }

    private static void recordGuestPassed() {
        synchronized (STATE_LOCK) {
            if (!botKnown()) return;
            botPassed++;
            botWait = 0;
            if (botPassed
                    >= MeeTubeChannelRoute.BOT_PASSES_TO_FORGET) {
                botAt = 0;
                botPassed = 0;
            }
        }
    }

    /**
     * Resolve provando o endereço, na disciplina do MeeTube:
     * VISIONOS primeiro; anti-robô ganha uma única nova
     * tentativa com visitorData novo e depois liga o freio
     * compartilhado; indisponível para o VISIONOS (infantil)
     * pergunta o IOS_PRODUCER; segmento numerado recusado prova
     * o HLS da mesma live e só então o IOS_PRODUCER. Nenhuma
     * superfície pergunta com o freio ligado, e a falha recente
     * da mesma live é compartilhada entre superfícies.
     */
    static Resolved resolve(String videoId, boolean forceFresh)
            throws Exception {
        return resolve(videoId, forceFresh, false, false);
    }

    /** Beta151: addressesRefused = o segmento recusou o
     * endereço em cache (403 tocando) — cache jovem não o
     * devolve de novo. urgent = quadra tocando renovando no
     * buffer que resta — sem dormir no espaçamento nem
     * atrás da falha compartilhada por 30 s. Sintonia fria
     * segue com cache, falha e espaçamento da beta150. */
    static Resolved resolve(String videoId, boolean forceFresh,
                            boolean addressesRefused,
                            boolean urgent) throws Exception {
        long now = System.currentTimeMillis();
        Resolved cached = CACHE.get(videoId);
        boolean cacheUsable = cached != null
                && now - cached.at < CACHE_MS;
        if (cacheUsable && (!forceFresh
                || !MeeTubeChannelRoute.freshAskAllowed(
                        true, now - cached.at,
                        addressesRefused)))
            return cached;
        // Falha recente da mesma live é compartilhada também
        // contra pedido fresco de outra superfície: reperguntar
        // o que acabou de falhar é a martelada que liga o
        // freio (beta150).
        Failure failure = FAILURES.get(videoId);
        if (failure != null
                && MeeTubeChannelRoute.sharedFailureBlocks(
                        now - failure.at, urgent))
            throw failure.error;
        long remaining = authenticated()?0:botRemainingMs(now);
        if (remaining > 0) {
            if (cacheUsable && !forceFresh) return cached;
            // Beta190: token vencido com refresh renova ANTES
            // do freio barrar; renovado, pergunta autenticado.
            // Refresh recusado nao pergunta ao visitante com
            // o freio ligado (nao martela nem religa o freio).
            if (!authRefresh.isEmpty() && refreshAuthToken())
                remaining = 0;
            else throw new BotCheck(remaining);
        }
        if (forceFresh) {
            CACHE.remove(videoId);
            FAILURES.remove(videoId);
        }
        paceGuestAsk(urgent);
        // Sondagem ao fim da espera: uma pergunta só, já com
        // visitorData novo (streams.ts), não a recusa primeiro.
        // Depois que uma passou, o visitorData que passou é o
        // que pergunta, como sempre — não um novo por pergunta.
        boolean probe = botKnown() && botPassed == 0;
        try {
            Resolved resolved = askGuest(videoId, probe);
            resolved.at = System.currentTimeMillis();
            CACHE.put(videoId, resolved);
            FAILURES.remove(videoId);
            recordGuestPassed();
            return resolved;
        } catch (BotCheck bot) {
            throw bot;
        } catch (LiveEnded ended) {
            throw ended;
        } catch (Exception e) {
            FAILURES.put(videoId, new Failure(e,
                    System.currentTimeMillis()));
            throw e;
        }
    }

    /** Espaçamento global entre perguntas ao visitante
     * (beta150): a fila de resolução é única, então esperar
     * aqui espaça quadras, prévias e tela cheia no mesmo
     * ritmo — nunca rajada paralela contra o YouTube. */
    private static synchronized void paceGuestAsk(boolean urgent)
            throws Exception {
        long delay = MeeTubeChannelRoute.guestAskDelayMs(
                lastGuestAskAt, System.currentTimeMillis(),
                urgent);
        if (delay > 0) Thread.sleep(delay);
        lastGuestAskAt = System.currentTimeMillis();
    }

    private static Resolved askGuest(String videoId, boolean probe)
            throws Exception {
        if(!tokenValid(System.currentTimeMillis()))refreshAuthToken();
        if(tokenValid(System.currentTimeMillis())){
            try{
                Resolved tv=ask(videoId,visitorId,2);
                tv.client="TVHTML5";
                probe(tv,2);
                return tv;
            }catch(Exception tvFailed){
                if(tvFailed instanceof LiveEnded)throw tvFailed;
                // Beta193: 401 = token recusado, igual a
                // pagina (refusedToken): renova forcado uma
                // vez e pergunta de novo autenticado antes
                // de cair no visitante anti-robo.
                if(String.valueOf(tvFailed.getMessage())
                        .contains("401")&&refreshAuthToken(true)){
                    try{
                        Resolved tv=ask(videoId,visitorId,2);
                        tv.client="TVHTML5";
                        probe(tv,2);
                        return tv;
                    }catch(Exception again){
                        if(again instanceof LiveEnded)
                            throw again;
                    }
                }
                // Token recusado nao liga freio: cai no visitante.
            }
        }
        String visitor = visitor(probe);
        List<String> failures = new ArrayList<>();
        Resolved vision;
        try {
            vision = ask(videoId, visitor, 0);
        } catch (Playability refused) {
            if (refused.botCheck()) {
                if (probe) throw recordBotRefusal();
                // Uma única nova tentativa com visitorData novo.
                try {
                    vision = ask(videoId, visitor(true), 0);
                } catch (Playability again) {
                    if (again.botCheck()) throw recordBotRefusal();
                    throw again;
                }
            } else if ("UNPLAYABLE".equals(refused.status)) {
                failures.add("VISIONOS: " + refused.getMessage());
                return askProducer(videoId, visitor, failures,
                        refused);
            } else {
                throw refused;
            }
        }
        vision.client = "VISIONOS";
        try {
            probe(vision, 0);
            return vision;
        } catch (Exception segment) {
            failures.add("VISIONOS: " + segment.getMessage());
            return askProducer(videoId, visitor, failures, segment);
        }
    }

    private static Resolved askProducer(String videoId,
                                        String visitor,
                                        List<String> failures,
                                        Exception first)
            throws Exception {
        try {
            Resolved producer = ask(videoId, visitor, 1);
            producer.client = "IOS_PRODUCER";
            probe(producer, 1);
            return producer;
        } catch (Playability refused) {
            if (refused.botCheck()) throw recordBotRefusal();
            failures.add("IOS_PRODUCER: " + refused.getMessage());
            // A recusa que manda é a primeira (streams.ts): o
            // diagnóstico agregado viaja na mensagem.
            if (first instanceof Playability)
                throw new Playability(
                        ((Playability) first).status,
                        ((Playability) first).reasonText
                                + " [" + String.join("; ", failures)
                                + "]");
            throw new IllegalStateException(
                    String.join("; ", failures));
        } catch (LiveEnded ended) {
            throw ended;
        } catch (Exception e) {
            failures.add("IOS_PRODUCER: " + e.getMessage());
            throw new IllegalStateException(
                    String.join("; ", failures));
        }
    }

    /** Prova de segmento: áudio e vídeo numerados com cabeça da
     * live; recusados, o manifesto HLS da mesma live com
     * variante e segmento vivos vira a rota (hlsOnly). */
    private static void probe(Resolved resolved, int client)
            throws Exception {
        String agent = agentOf(client);
        Format audio = chooseAudio(resolved.audios);
        if (audio != null && !resolved.videos.isEmpty()) {
            try {
                probeSegment(audio.url, agent, true);
                Format video = chooseVideo(resolved.videos, 720);
                if (video != null)
                    probeSegment(video.url, agent, false);
                return;
            } catch (Exception numbered) {
                if (resolved.hls.isEmpty()) throw numbered;
                probeHls(resolved, agent);
                resolved.hlsOnly = true;
                return;
            }
        }
        if (!resolved.hls.isEmpty()) {
            probeHls(resolved, agent);
            resolved.hlsOnly = resolved.videos.isEmpty()
                    || resolved.audios.isEmpty();
            return;
        }
        throw new IllegalStateException("sem rota provada");
    }

    private static void probeSegment(String url, String agent,
                                     boolean needHead)
            throws Exception {
        HttpURLConnection connection = open(url, agent);
        try {
            int code = connection.getResponseCode();
            String head = connection.getHeaderField("X-Head-Seqnum");
            int read = readSome(connection);
            if (code < 200 || code >= 300 || read <= 0
                    || (needHead && head == null))
                throw new IllegalStateException(
                        "segmento recusado " + code);
        } finally {
            connection.disconnect();
        }
    }

    private static void probeHls(Resolved resolved, String agent)
            throws Exception {
        String manifest = get(resolved.hls, agent);
        String variant = lastUrlLine(manifest);
        if (variant.isEmpty())
            throw new IllegalStateException("HLS sem variante");
        String segment = lastUrlLine(get(variant, agent));
        if (segment.isEmpty())
            throw new IllegalStateException("HLS sem segmento");
        probeSegment(segment, agent, false);
    }

    private static String lastUrlLine(String text) {
        String found = "";
        for (String line : text.split("\n")) {
            String trimmed = line.trim();
            if (trimmed.startsWith("http")) found = trimmed;
        }
        return found;
    }

    private static HttpURLConnection open(String url, String agent)
            throws Exception {
        HttpURLConnection connection =
                (HttpURLConnection) new URL(url).openConnection();
        connection.setConnectTimeout(8000);
        connection.setReadTimeout(10000);
        connection.setRequestProperty("User-Agent", agent);
        return connection;
    }

    private static int readSome(HttpURLConnection connection)
            throws Exception {
        InputStream stream = connection.getResponseCode() >= 200
                && connection.getResponseCode() < 300
                ? connection.getInputStream()
                : connection.getErrorStream();
        if (stream == null) return 0;
        try {
            byte[] buffer = new byte[4096];
            int total = 0;
            int read;
            while (total < buffer.length
                    && (read = stream.read(buffer, total,
                            buffer.length - total)) > 0)
                total += read;
            return total;
        } finally {
            stream.close();
        }
    }

    private static String agentOf(int client) {
        if (client == 2)
            return "Mozilla/5.0 (SMART-TV; Linux; Tizen 6.0) "
                    + "AppleWebKit/538.1 (KHTML, like Gecko) "
                    + "Version/6.0 TV Safari/538.1";
        if (client == 1)
            return "com.google.ios.youtubeproducer/0.147.945 "
                    + "(iPhone16,2; U; CPU iOS 18_3_2 like Mac OS X;)";
        return "Mozilla/5.0 (Macintosh; Intel Mac OS X 15_7_3) "
                + "AppleWebKit/605.1.15 (KHTML, like Gecko) "
                + "Version/26.0 Safari/605.1.15";
    }

    /** visitorData guardado por uma semana; novo só quando
     * vence ou quando o anti-robô pede a única nova tentativa. */
    private static String visitor(boolean fresh) throws Exception {
        if (!fresh && !visitorId.isEmpty()
                && System.currentTimeMillis() - visitorAt
                        < 7L * 24 * 3600 * 1000)
            return visitorId;
        String body = get("https://www.youtube.com/sw.js_data",
                agentOf(0));
        Matcher matcher = VISITOR.matcher(body);
        if (!matcher.find())
            throw new IllegalStateException("sem visitorData");
        synchronized (STATE_LOCK) {
            visitorId = matcher.group(1);
            visitorAt = System.currentTimeMillis();
            return visitorId;
        }
    }

    private static Resolved ask(String videoId, String visitor,
                                int which) throws Exception {
        JSONObject client = new JSONObject();
        String name;
        String version;
        String agent = agentOf(which);
        if (which == 2) {
            name = "7";
            version = "7.20251217.00.00";
            client.put("clientName", "TVHTML5");
            client.put("clientVersion", version);
            client.put("deviceMake", "Samsung");
            client.put("deviceModel", "TV");
            client.put("userAgent", agent);
            client.put("osName", "Tizen");
            client.put("osVersion", "6.0");
        } else if (which == 1) {
            name = "92";
            version = "0.147.945";
            client.put("clientName", "IOS_PRODUCER");
            client.put("clientVersion", version);
            client.put("deviceMake", "Apple");
            client.put("deviceModel", "iPhone16,2");
            client.put("userAgent", agent);
            client.put("osName", "iPhone");
            client.put("osVersion", "18.3.2.22D82");
        } else {
            name = "101";
            version = "1.02";
            client.put("clientName", "VISIONOS");
            client.put("clientVersion", version);
            client.put("deviceMake", "Apple");
            client.put("deviceModel", "RealityDevice17,1");
            client.put("userAgent", agent);
            client.put("osName", "visionOS");
            client.put("osVersion", "26.5.23O471");
        }
        client.put("hl", "en");
        client.put("timeZone", "UTC");
        client.put("utcOffsetMinutes", 0);
        client.put("visitorData", visitor);
        JSONObject context = new JSONObject().put("client", client);
        String askUrl = "https://www.youtube.com/youtubei/v1/player"
                + "?prettyPrint=false";
        String askVisitor = visitor;
        if (which == 2) {
            // Beta193: contexto real do /tv + chave, como a
            // pagina pergunta logada (ask$8). Sem isso o
            // TVHTML5 sintetico era recusado e o quadrante
            // caia no visitante anti-robo mesmo com login.
            String[] tv = tvContext();
            if (tv != null) {
                try {
                    context = new JSONObject(tv[0]);
                    JSONObject tvClient = context
                            .optJSONObject("client");
                    if (tvClient != null) {
                        version = tvClient.optString(
                                "clientVersion", version);
                        String tvVisitor = tvClient.optString(
                                "visitorData");
                        if (!tvVisitor.isEmpty())
                            askVisitor = tvVisitor;
                    }
                    if (!authChannel.isEmpty())
                        context.put("user", new JSONObject()
                                .put("onBehalfOfUser",
                                        authChannel));
                    askUrl = "https://www.youtube.com"
                            + "/youtubei/v1/player?key=" + tv[1]
                            + "&prettyPrint=false";
                } catch (Exception ignored) {}
            }
        }
        JSONObject body = new JSONObject()
                .put("context", context)
                .put("videoId", videoId)
                .put("playbackContext", new JSONObject().put(
                        "contentPlaybackContext", new JSONObject()
                                .put("html5Preference",
                                        "HTML5_PREF_WANTS")))
                .put("contentCheckOk", true)
                .put("racyCheckOk", true);
        String text = post(askUrl, body.toString(), agent,
                name, version, askVisitor);
        return parse(new JSONObject(text));
    }

    /** Parse da resposta do player (testável sem rede): status e
     * motivo da recusa preservados, nunca só o código. */
    static Resolved parse(JSONObject root) throws Exception {
        JSONObject status = root.optJSONObject("playabilityStatus");
        String state = status == null ? "" : status.optString("status");
        String reason = status == null ? "" : status.optString("reason");
        JSONObject details = root.optJSONObject("videoDetails");
        boolean live = details != null && details.optBoolean("isLive");
        if (!"OK".equals(state))
            throw new Playability(state, reason);
        if (!live)
            throw new LiveEnded("live encerrada");
        JSONObject streaming = root.optJSONObject("streamingData");
        if (streaming == null)
            throw new IllegalStateException("sem streamingData");
        Resolved resolved = new Resolved();
        JSONArray formats = streaming.optJSONArray("adaptiveFormats");
        if (formats != null) {
            for (int i = 0; i < formats.length(); i++) {
                JSONObject item = formats.getJSONObject(i);
                double target = item.optDouble("targetDurationSec", 0);
                if (target <= 0) continue;
                Format format = formatOf(item);
                if (format.url.isEmpty()) continue;
                if (format.video() && playableVideo(format)) {
                    resolved.videos.add(format);
                    if (resolved.segment <= 0) {
                        resolved.segment = target;
                        resolved.dvr = item.optDouble(
                                "maxDvrDurationSec", 0);
                    }
                } else if (!format.video() && playableAudio(format)) {
                    resolved.audios.add(format);
                }
            }
        }
        // HLS sempre guardado, mesmo com formatos: é a rota
        // alternada do motor quando a primeira não dá quadro.
        resolved.hls = streaming.optString("hlsManifestUrl");
        if (resolved.videos.isEmpty() || resolved.audios.isEmpty()) {
            if (!resolved.hls.isEmpty()) return resolved;
            throw new IllegalStateException("sem formatos live");
        }
        return resolved;
    }

    private static boolean playableVideo(Format format) {
        if (!(format.avc() || format.vp9() || format.av1()))
            return false;
        // HDR (vp09.02 / av01 10-bit) fora: o Stick e a página
        // tratam à parte; SDR sempre existe ao lado na live.
        return !format.mime.contains("vp09.02")
                && !format.mime.matches(".*av01\\.\\d+\\.\\d+[MH]\\.10.*");
    }

    private static boolean playableAudio(Format format) {
        return (format.aac() || format.opus())
                && format.channels <= 2;
    }

    private static Format formatOf(JSONObject item) {
        Format format = new Format();
        format.itag = item.optInt("itag");
        format.url = item.optString("url");
        format.mime = item.optString("mimeType");
        format.width = item.optInt("width");
        format.height = item.optInt("height");
        format.fps = item.optInt("fps");
        format.bitrate = item.optInt("averageBitrate",
                item.optInt("bitrate"));
        format.length = item.optLong("contentLength");
        // Live sem approxDurationMs: optDouble sem
        // fallback devolve NaN, e o JSONObject recusa
        // NaN ("Forbidden numeric value: NaN") — a
        // primeira sintonia morria sempre e só a
        // segunda, por HLS, entrava (vídeo do Helber
        // na beta140, TN↔C5N em Canais). Duração
        // ausente é 0, como o resto do parse.
        format.duration = item.optDouble(
                "approxDurationMs", 0) / 1000.0;
        format.init = range(item.optJSONObject("initRange"));
        format.index = range(item.optJSONObject("indexRange"));
        format.lmt = item.optString("lastModified");
        format.xtags = item.optString("xtags");
        JSONObject track = item.optJSONObject("audioTrack");
        format.track = track == null ? "" : track.optString("id");
        format.drc = item.optBoolean("isDrc");
        format.channels = item.optInt("audioChannels");
        return format;
    }

    private static long[] range(JSONObject range) {
        if (range == null) return null;
        return new long[] { range.optLong("start"),
                range.optLong("end") };
    }

    /**
     * Melhor vídeo até o teto: altura, fps, codec (até 1080p o
     * H.264 é o caminho seguro do Stick; acima dele só VP9/AV1
     * existem) e bitrate. Sem candidato no teto, o menor acima.
     */
    static Format chooseVideo(List<Format> videos, int maxHeight) {
        // Quadra (teto <= 720p, beta156): fps limitado a 30
        // e codec manda antes do fps — 720p30 AVC é o
        // caminho seguro do Stick; 720p60 VP9/AV1 ganhava
        // de 720p30 AVC e a quadra nascia pesada ao lado
        // das irmãs. Tela cheia mantém altura/fps primeiro.
        boolean tile = maxHeight > 0 && maxHeight <= 720;
        List<Format> sorted = new ArrayList<>(videos);
        if (tile) {
            List<Format> calm = new ArrayList<>();
            for (Format f : sorted)
                if (f.fps <= 31) calm.add(f);
            if (!calm.isEmpty()) sorted = calm;
            sorted.sort(Comparator
                    .comparingInt((Format f) -> f.height)
                    .thenComparingInt(
                            MeeTubeStreamResolver::codecRank)
                    .thenComparingInt(f -> f.fps)
                    .thenComparingInt(f -> f.bitrate)
                    .reversed());
        } else {
            sorted.sort(Comparator
                    .comparingInt((Format f) -> f.height)
                    .thenComparingInt(f -> f.fps)
                    .thenComparingInt(
                            MeeTubeStreamResolver::codecRank)
                    .thenComparingInt(f -> f.bitrate)
                    .reversed());
        }
        for (Format format : sorted)
            if (format.height <= maxHeight) return format;
        return sorted.isEmpty() ? null
                : sorted.get(sorted.size() - 1);
    }

    private static int codecRank(Format format) {
        if (format.height > 1080)
            return format.vp9() ? 2 : format.av1() ? 1 : 0;
        return format.avc() ? 2 : format.vp9() ? 1 : 0;
    }

    /** Áudio original estéreo de maior bitrate (AAC primeiro). */
    static Format chooseAudio(List<Format> audios) {
        Format best = null;
        for (Format format : audios) {
            if (format.drc) continue;
            if (best == null
                    || (format.aac() && !best.aac())
                    || (format.aac() == best.aac()
                            && format.bitrate > best.bitrate))
                best = format;
        }
        if (best == null && !audios.isEmpty()) best = audios.get(0);
        return best;
    }

    /** JSON de carga do motor nativo (o mesmo contrato da página). */
    static JSONObject loadJson(Resolved resolved, int maxHeight,
                               double volume) throws Exception {
        return loadJson(resolved, maxHeight, volume, false);
    }

    static JSONObject loadJson(Resolved resolved, int maxHeight,
                               double volume, boolean preferHls)
            throws Exception {
        JSONObject load = new JSONObject();
        load.put("g", 1);
        load.put("rate", 1);
        load.put("volume", finite(volume));
        if (!resolved.hls.isEmpty()
                && (preferHls || resolved.hlsOnly
                        || resolved.videos.isEmpty()
                        || resolved.audios.isEmpty())) {
            load.put("hls", resolved.hls);
            return load;
        }
        Format video = chooseVideo(resolved.videos, maxHeight);
        Format audio = chooseAudio(resolved.audios);
        if (video == null || audio == null)
            throw new IllegalStateException("sem par vídeo/áudio");
        load.put("video", new JSONArray().put(sent(video)));
        load.put("audio", new JSONArray().put(sent(audio)));
        load.put("v", 0);
        load.put("a", 0);
        load.put("live", new JSONObject()
                .put("segment", finite(resolved.segment))
                .put("dvr", finite(resolved.dvr)));
        return load;
    }

    /** Número que vai para o JSON da carga nunca é NaN nem
     * infinito: o JSONObject do Android recusa os dois
     * ("Forbidden numeric value") e a sintonia morre antes
     * de começar (beta141). Ausente/inválido vira 0. */
    static double finite(double value) {
        return Double.isFinite(value) && value > 0 ? value : 0;
    }

    private static JSONObject sent(Format format) throws Exception {
        JSONObject sent = new JSONObject();
        sent.put("itag", format.itag);
        sent.put("url", format.url);
        sent.put("mime", format.mime);
        sent.put("width", format.width);
        sent.put("height", format.height);
        sent.put("lines", format.height);
        sent.put("fps", format.fps);
        sent.put("bitrate", format.bitrate);
        sent.put("length", format.length);
        sent.put("duration", finite(format.duration));
        if (format.init != null)
            sent.put("init", new JSONArray()
                    .put(format.init[0]).put(format.init[1]));
        if (format.index != null)
            sent.put("index", new JSONArray()
                    .put(format.index[0]).put(format.index[1]));
        sent.put("lmt", format.lmt);
        sent.put("xtags", format.xtags);
        sent.put("track", format.track);
        sent.put("drc", format.drc);
        sent.put("channels", format.channels);
        return sent;
    }

    private static String get(String url, String agent)
            throws Exception {
        HttpURLConnection connection =
                (HttpURLConnection) new URL(url).openConnection();
        connection.setConnectTimeout(10000);
        connection.setReadTimeout(15000);
        connection.setRequestProperty("User-Agent", agent);
        return read(connection);
    }

    private static String post(String url, String body, String agent,
                               String clientName, String clientVersion,
                               String visitor) throws Exception {
        HttpURLConnection connection =
                (HttpURLConnection) new URL(url).openConnection();
        connection.setConnectTimeout(10000);
        connection.setReadTimeout(15000);
        connection.setRequestMethod("POST");
        connection.setDoOutput(true);
        connection.setRequestProperty("Content-Type",
                "application/json");
        connection.setRequestProperty("User-Agent", agent);
        connection.setRequestProperty("X-YouTube-Client-Name",
                clientName);
        connection.setRequestProperty("X-YouTube-Client-Version",
                clientVersion);
        connection.setRequestProperty("X-Goog-Visitor-Id", visitor);
        if(bearerFor(clientName,System.currentTimeMillis())){
            connection.setRequestProperty("Authorization","Bearer "+authToken);
            if(!authChannel.isEmpty())connection.setRequestProperty("X-Goog-PageId",authChannel);
            connection.setRequestProperty("Origin","https://www.youtube.com");
        }
        try (OutputStream out = connection.getOutputStream()) {
            out.write(body.getBytes(StandardCharsets.UTF_8));
        }
        return read(connection);
    }

    private static String read(HttpURLConnection connection)
            throws Exception {
        int code = connection.getResponseCode();
        InputStream stream = code >= 200 && code < 300
                ? connection.getInputStream()
                : connection.getErrorStream();
        StringBuilder text = new StringBuilder();
        if (stream != null) {
            try (BufferedReader reader = new BufferedReader(
                    new InputStreamReader(stream,
                            StandardCharsets.UTF_8))) {
                String line;
                while ((line = reader.readLine()) != null)
                    text.append(line);
            }
        }
        if (code < 200 || code >= 300)
            throw new IllegalStateException("HTTP " + code);
        return text.toString();
    }
}
