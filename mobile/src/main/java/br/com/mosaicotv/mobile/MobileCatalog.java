package br.com.mosaicotv.mobile;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Catálogo do Mosaico Mobile — igual ao da TV (beta10): o catálogo
 * completo vem do mesmo catálogo remoto curado da TV
 * (TvCatalogBridge: Gaules, TV Aberta, Mundo 2 e listas por país),
 * baixado e cacheado no aparelho. A lista embutida abaixo é só a
 * reserva offline do primeiro uso, até o catálogo da TV chegar;
 * ids antigos têm apelido para o id da TV, para favorito e sessão
 * salvos continuarem valendo.
 */
final class MobileCatalog {

    static final String COL_FAVORITES = "Favoritos";
    static final String COL_GAULES = "Gaules";
    static final String COL_TV_ABERTA = "TV Aberta";
    static final String COL_MUNDO2 = "Mundo 2";
    static final String COL_CUSTOM = "Minhas Listas";

    static final class Channel {
        final String id;
        final String name;
        final String country;
        final String collection;
        final String url;
        /** Logo oficial do catálogo/playlist (reserva do card da
         *  home); vazio quando a fonte não publica nenhum. */
        final String logoUrl;

        Channel(String id, String name, String country, String collection, String url) {
            this(id, name, country, collection, url, "");
        }

        Channel(String id, String name, String country, String collection,
                String url, String logoUrl) {
            this.id = id;
            this.name = name;
            this.country = country;
            this.collection = collection;
            this.url = url;
            this.logoUrl = logoUrl == null ? "" : logoUrl;
        }
    }

    private MobileCatalog() {}

    static List<Channel> builtInChannels() {
        List<Channel> list = new ArrayList<>();
        // TV Aberta SP (sem religiosos, HLS diretos verificados)
        list.add(new Channel("BR:Globo", "Globo SP", "BR", COL_TV_ABERTA, "https://cdn-6.nxplay.com.br/GLOBO_SP_TK/index.m3u8"));
        list.add(new Channel("BR:Record", "Record SP", "BR", COL_TV_ABERTA, "https://cdn-6.nxplay.com.br/RECORD_SP/index.m3u8"));
        // CNN Brasil: sem HLS oficial aberto; sinal oficial é a live do
        // canal no YouTube (mesma da TV, video_id pelo snapshot).
        list.add(new Channel("BR:CNN Brasil", "CNN Brasil", "BR", COL_TV_ABERTA, MobileYoutubeLive.PREFIX + "UCvdwhh_fDyWccR42-rReZLw"));
        list.add(new Channel("BR:TV Brasil", "TV Brasil", "BR", COL_TV_ABERTA, "https://tvbrasil-stream.ebc.com.br/index.m3u8"));
        list.add(new Channel("BR:Canal Gov", "Canal Gov", "BR", COL_TV_ABERTA, "https://canalgov-stream.ebc.com.br/index.m3u8"));
        list.add(new Channel("BR:Canal Educacao", "Canal Educação", "BR", COL_TV_ABERTA, "https://canaleducacao-stream.ebc.com.br/index.m3u8"));
        list.add(new Channel("BR:Record News", "Record News", "BR", COL_TV_ABERTA, "https://jmp2.uk/plu-6102e04e9ab1db0007a980a1.m3u8"));
        list.add(new Channel("BR:SBT News", "SBT News", "BR", COL_TV_ABERTA, "https://dai.google.com/linear/hls/event/1XSOdtQ0SH2G8OEmEfGgjQ/master.m3u8"));
        list.add(new Channel("BR:Rede Brasil", "Rede Brasil", "BR", COL_TV_ABERTA, "https://redebrasil.nuvemplay.live/hls/stream.m3u8"));
        list.add(new Channel("BR:ISTV", "ISTV", "BR", COL_TV_ABERTA, "https://stmv1.srvstm.com/sistema7933/sistema7933/playlist.m3u8"));
        list.add(new Channel("BR:Rede NGT", "Rede NGT", "BR", COL_TV_ABERTA, "https://isaocorp.cloudecast.com/ngt/index.m3u8"));
        list.add(new Channel("BR:BMC News", "BM&C News", "BR", COL_TV_ABERTA, "https://jmp2.uk/plu-666c9c60a7efd40008f552f0.m3u8"));
        list.add(new Channel("BR:VEJA Mais", "VEJA+ TV", "BR", COL_TV_ABERTA, "https://gpa-vja.otteravision.com/gpa/vja/vja.m3u8"));

        // Mundo 2 (Notícias primeiro · América do Sul, Central, México e Lusófonos)
        // Argentina
        list.add(m2("AR:TN", "TN Noticias", "AR", "https://live-01-01-tn.vodgc.net/TN_DAI_Beta/index.m3u8"));
        list.add(m2("AR:A24", "A24", "AR", "https://g1.proy-hor.transport.edge-access.net/a15/ngrp:a24-100056_all/Playlist.m3u8"));
        list.add(m2("AR:Canal 26", "Canal 26", "AR", "https://stream-gtlc.telecentro.net.ar/hls/canal26hls/main.m3u8"));
        list.add(m2("AR:24-7 Noticias", "24/7 Canal de Noticias", "AR", "https://panel.host-live.com:19360/cn247tv/cn247tv.m3u8"));
        list.add(m2("AR:CNM Noticias", "CNM Noticias", "AR", "https://vivo.solumedia.com:19360/moreno953/moreno953.m3u8"));
        list.add(m2("AR:Mercurio", "Mercurio Noticias", "AR", "https://videostream.shockmedia.com.ar/hls/mercuriotv/mercuriotv.m3u8"));

        // Bolívia
        list.add(m2("BO:Unitel Tarija", "Unitel Tarija", "BO", "https://edge.enhdtv.com/global/index.m3u8"));
        list.add(m2("BO:UMSA TVU", "UMSA TVU La Paz", "BO", "https://edge.enhdtv.com/8190/index.m3u8"));
        list.add(m2("BO:TV Latina", "TV Latina", "BO", "https://castv10.plugstreaming.com:19360/redtv/redtv.m3u8"));
        list.add(m2("BO:Mega Amazonia", "Radio Mega TV Amazonia", "BO", "https://ares.disfrutaenlared.com:1936/megatv/megatv/playlist.m3u8"));
        list.add(m2("BO:AYNI TV", "AYNI TV", "BO", "https://edge.enhdtv.com/aynitv/index.m3u8"));

        // Chile
        list.add(m2("CL:T13", "T13 En Vivo", "CL", "https://redirector.dps.live/hls/t13/playlist.m3u8"));
        list.add(m2("CL:ADN TV", "ADN TV", "CL", "https://redirector.rudo.video/hls-video/931b584451fa6dd1313ee66efbfd5802e3f3bcea/adntv/adntv.smil/playlist.m3u8"));
        list.add(m2("CL:Puranoticia", "Puranoticia TV", "CL", "https://pnt.janusmedia.tv/hls/pnt.m3u8"));
        list.add(m2("CL:Canal 13", "Canal 13", "CL", "https://redirector.dps.live/hls/13cl/playlist.m3u8"));
        list.add(m2("CL:UCV TV", "UCV TV", "CL", "https://unlimited1-cl-isp.dps.live/ucvtv2/ucvtv2.smil/playlist.m3u8"));

        // Colômbia
        list.add(m2("CO:NTN24", "NTN24", "CO", "https://stream1.bitred.cl/ntn24/index.m3u8"));
        list.add(m2("CO:90 Minutos", "Noticiero 90 Minutos", "CO", "https://play.cdn.enetres.net/621B146D29C541AFB1507809F038F471021/021/playlist.m3u8"));
        list.add(m2("CO:Red Mas", "Red+ Noticias", "CO", "https://inforedvos.lcdn.claro.net.co/Content/HLS_HLS_DIR/Live/channel(REDMASHDWEB)/master.m3u8"));
        list.add(m2("CO:Momento24", "Momento24", "CO", "https://backupmaxmedia.hvmultiplay.com/hls/stream2/momento24.m3u8"));
        list.add(m2("CO:Blu Radio", "Blu Radio", "CO", "https://mdstrm.com/live-stream-playlist/58d1921a72e2b22e2905e493.m3u8"));

        // Costa Rica
        list.add(m2("CR:Repretel 6", "Repretel Canal 6", "CR", "https://ddycmnicl95kp.cloudfront.net/live/w0wu3g4t42xb/master.m3u8"));
        list.add(m2("CR:Repretel 11", "Repretel Canal 11", "CR", "https://ddycmnicl95kp.cloudfront.net/live/ez84cni2g3hk/master.m3u8"));
        list.add(m2("CR:Repretel 2", "Repretel Canal 2", "CR", "https://ddycmnicl95kp.cloudfront.net/live/8z1ixxkvuft1/master.m3u8"));
        list.add(m2("CR:Repretel 4", "Repretel Canal 4", "CR", "https://ddycmnicl95kp.cloudfront.net/live/1a04m9qnerwa/master.m3u8"));
        list.add(m2("CR:Norte Info", "Norte Informativo TV", "CR", "https://videohd.live:19360/8076/8076.m3u8"));

        // Cuba
        list.add(m2("CU:Prensa Latina", "Prensa Latina TV", "CU", "https://eu1.servers10.com:8081/8192/index.m3u8"));
        list.add(m2("CU:TV Marti", "Radio y TV Martí", "CU", "https://ocb-ingest.akamaized.net/hls/live/2037032/tvmc01/playlist.m3u8"));

        // Equador
        list.add(m2("EC:Ecuavisa", "Ecuavisa Guayaquil", "EC", "https://dai.google.com/linear/hls/event/GyPkTVDZSXGhpOvxPK7m2g/master.m3u8"));
        list.add(m2("EC:Ecuador TV", "Ecuador TV", "EC", "https://video-eu1.streamerr.co/hls/s64029a8fdf/live.m3u8"));
        list.add(m2("EC:Ecotel TV", "Ecotel TV", "EC", "https://ecoteltv.streamseguro.com:5443/LiveApp/streams/streaming.m3u8"));
        list.add(m2("EC:Oromar TV", "Oromar TV", "EC", "https://stream.oromar.tv/hls/oromartv.m3u8"));
        list.add(m2("EC:Canal Sur", "Canal Sur", "EC", "https://canalsur.streamseguro.com/hls/canalsur-master.m3u8"));

        // El Salvador
        list.add(m2("SV:RTV 57", "RTV Canal 57", "SV", "https://stream.giostreaming.app/rtvcanal57/rtvcanal57.m3u8"));
        list.add(m2("SV:Megavision 21", "Megavisión Canal 21", "SV", "https://mgvchannel21-ioriver-cdn.encoders.immergo.tv/master.m3u8"));
        list.add(m2("SV:Canal 11", "Canal 11 TuTV", "SV", "https://stream.giostreaming.app/canal11/canal11.m3u8"));
        list.add(m2("SV:Canal TRV", "Canal TRV", "SV", "https://stream.ontvmx.com/ontv/CNMLXR0Z6FPtGdjcI4/playlist.m3u8"));
        list.add(m2("SV:Asamblea", "Asamblea Legislativa SV", "SV", "https://streaming.asamblea.gob.sv/hls/plenariahd.m3u8"));

        // Guatemala
        list.add(m2("GT:World TV", "World TV Guatemala", "GT", "https://183.giatvcdn.com/giatv/giatv-worldtvgt/worldtvgt/playlist.m3u8"));
        list.add(m2("GT:Multivision 3", "Multivisión Canal 3", "GT", "https://stream.digitalgt.com:3136/live/multivisionlive.m3u8"));
        list.add(m2("GT:MAS TV", "MAS TV", "GT", "https://cdn.streamhispanatv.net:3011/live/mastvgtlive.m3u8"));
        list.add(m2("GT:Canal 13", "Canal 13 Esquipulas", "GT", "https://tv91.hostingnuclear.com:19360/intercable/intercable.m3u8"));
        list.add(m2("GT:Sol TV", "Sol TV", "GT", "https://cdn.streamhispanatv.net:3409/live/soltvlive.m3u8"));

        // Honduras
        list.add(m2("HN:TSi", "TSi Noticias", "HN", "https://streaming.onnethn.com/TSI/index.m3u8"));
        list.add(m2("HN:VTV", "VTV Honduras", "HN", "https://streaming.onnethn.com/VTV/playlist.m3u8"));
        list.add(m2("HN:ICN Digital", "ICN Digital", "HN", "https://streaming.icndigital.com/live_output/icn_live_stream_1.m3u8"));
        list.add(m2("HN:Mas Noticias", "Mas Noticias TV", "HN", "https://www.amixtv.com:8081/mntvh/index.m3u8"));
        list.add(m2("HN:Maya TV", "Maya TV", "HN", "https://media.streambrothers.com:19360/8036/8036.m3u8"));

        // México
        list.add(m2("MX:ADN 40", "ADN 40", "MX", "https://mdstrm.com/live-stream-playlist/60b578b060947317de7b57ac.m3u8"));
        list.add(m2("MX:Estrella News", "Estrella News", "MX", "https://estrella-news-oando.amagi.tv/playlist.m3u8"));
        list.add(m2("MX:AMX Noticias", "AMX Noticias", "MX", "https://5e50264bd6766.streamlock.net/mexiquense2/videomexiquense2/playlist.m3u8"));
        list.add(m2("MX:PSN", "PSN Noticias", "MX", "https://srspsn.live/live/livestream.m3u8"));

        // Nicarágua & Panamá
        list.add(m2("NI:TN8", "TN8", "NI", "https://streamingcws30.com/tn8/videotn8/playlist.m3u8"));
        list.add(m2("NI:Canal 10", "Canal 10 Nicaragua", "NI", "https://ddycmnicl95kp.cloudfront.net/live/ja5k3h31wv9r/master.m3u8"));
        list.add(m2("PA:Radio Ancon", "Radio Ancón", "PA", "https://www.streaming507.net:19360/anconvideo/anconvideo.m3u8"));
        list.add(m2("PA:Nex TV", "Nex TV", "PA", "https://video.ejeserver.com/live/nextv.m3u8"));

        // Paraguai & Peru
        list.add(m2("PY:A24 PY", "A24 Paraguay", "PY", "https://a24-live.argosworkspace.com/a24/index.m3u8"));
        list.add(m2("PY:Mega TV", "Mega TV", "PY", "https://www.desde-paraguay.com/mega.m3u8"));
        list.add(m2("PY:America PY", "América Paraguay", "PY", "https://america-live.argosworkspace.com/america/index.m3u8"));
        list.add(m2("PY:Paraguay TV", "Paraguay TV", "PY", "https://stream.paraguaytv.gov.py/memfs/bbe36fed-9b49-4d1d-adaa-4bd6d1b2e386.m3u8"));
        list.add(m2("PE:Latina 24-7", "Latina Noticias 24/7", "PE", "https://dai.google.com/linear/hls/event/oYQGDqEGTmGdHE_fz9oLlg/master.m3u8"));
        list.add(m2("PE:Qosqo Times", "Qosqo Times", "PE", "https://live-evg5.tv360.bitel.com.pe/bitel/qosqo/playlist.m3u8"));
        list.add(m2("PE:VNP", "VNP Noticias", "PE", "https://videoserver.tmcreativos.com:19360/visionnoticias/visionnoticias.m3u8"));

        // Uruguai & Venezuela
        list.add(m2("UY:TELE 6", "TELE 6", "UY", "https://183.giatvcdn.com/ssh101/ssh101/tele6/playlist.m3u8"));
        list.add(m2("UY:Canal Once", "Canal Once Plus", "UY", "https://5e50264bd6766.streamlock.net/canal11ury/videocanal11ury/playlist.m3u8"));
        list.add(m2("UY:Canal ALMA", "Canal ALMA", "UY", "https://stmv1.voxtvhd.com.br/canalalmatv/canalalmatv/playlist.m3u8"));
        list.add(m2("VE:Globovision", "Globovisión", "VE", "https://59d39900ebfb8.streamlock.net/globo-720p/globo-720p/playlist.m3u8"));
        list.add(m2("VE:Telesur HD", "Telesur HD", "VE", "https://mblesmain01.telesur.ultrabase.net/mbliveMain/hd/playlist.m3u8"));
        list.add(m2("VE:Canal I", "Canal I", "VE", "https://streaming.canal-i.com/canal-i/live/master.m3u8"));
        list.add(m2("VE:UN24", "UN24", "VE", "https://59d39900ebfb8.streamlock.net/untv-720/untv-720/playlist.m3u8"));

        // Países de Língua Portuguesa (PT, AO, MZ, CV, GQ)
        list.add(m2("PT:RTP Noticias", "RTP Notícias", "PT", "https://streaming-live.rtp.pt/liverepeater/smil:rtpnHD.smil/playlist.m3u8"));
        list.add(m2("PT:CNN Portugal", "CNN Portugal", "PT", "https://github.com/thomraider12/canaistvpt/raw/main/m3u8s/cnnpt.m3u8"));
        list.add(m2("PT:TVI", "TVI", "PT", "https://raw.githubusercontent.com/thomraider12/canaistvpt/main/m3u8s/tvi.m3u8"));
        list.add(m2("PT:RTP1", "RTP1", "PT", "https://streaming-live.rtp.pt/liverepeater/smil:rtp1HD.smil/playlist.m3u8"));
        list.add(m2("PT:RTP Mundo", "RTP Mundo", "PT", "https://streaming-live.rtp.pt/liverepeater/smil:rtpi.smil/playlist.m3u8"));
        list.add(m2("PT:RTP Africa", "RTP África", "PT", "https://streaming-live.rtp.pt/liverepeater/smil:rtpafrica.smil/playlist.m3u8"));
        list.add(m2("PT:Porto Canal", "Porto Canal", "PT", "https://pull-live-156-1.global.ssl.fastly.net/pc5865dc25400thmb-ea6bf03b14fa318f7133/smil:pc1-jhrgyuoqe5865db-68tkgb14fa318f7133f03.smil/playlist.m3u8"));
        list.add(m2("AO:TV Zimbo", "TV Zimbo", "AO", "https://sgn-cdn-video.vods2africa.com/Tv-Zimbo/index.fmp4.m3u8"));
        list.add(m2("MZ:TVM", "TVM", "MZ", "https://stream.tvm.co.mz/hls/tvm/playlist.m3u8"));
        list.add(m2("MZ:TVM Int", "TVM Internacional", "MZ", "https://stream.tvm.co.mz/hls/tvmi/playlist.m3u8"));
        list.add(m2("MZ:EcoTV", "EcoTV", "MZ", "https://streaming.ecotv.co.mz/hls/index.m3u8"));
        list.add(m2("CV:TV Cidade", "TV Cidade", "CV", "https://stmv1.srvif.com/tvcidade/tvcidade/playlist.m3u8"));
        list.add(m2("GQ:SolTV", "SolTV", "GQ", "https://stream.solmediaeg.com/soltv/soltv.m3u8"));

        // Guianas & Suriname
        list.add(m2("GY:HGPTV", "HGPTV", "GY", "https://cdn-us-east-prod-ingest-infra-dacast-com.akamaized.net/8424fb7f-99a9-87ae-3861-f0620849d11c/source/index.m3u8"));
        list.add(m2("GF:Tele Peyi", "Télé Péyi", "GF", "https://edge20.vedge.infomaniak.com/livecast/ik:33dm06/manifest.m3u8"));
        list.add(m2("SR:Trishul", "Trishul Broadcasting", "SR", "https://live.suricloud.com/hls/tbntv/index.m3u8"));

        return Collections.unmodifiableList(list);
    }

    private static Channel m2(String id, String name, String country, String url) {
        return new Channel(id, name, country, COL_MUNDO2, url);
    }

    /** Faz o parse de uma playlist M3U/M3U8 própria do usuário. */
    static List<Channel> parseM3u(String content, String listName) {
        if (content == null || content.trim().isEmpty()) return Collections.emptyList();
        List<Channel> out = new ArrayList<>();
        String pendingName = null;
        String pendingLogo = "";
        int index = 0;
        for (String raw : content.split("\\r?\\n")) {
            String line = raw.trim();
            if (line.isEmpty()) continue;
            if (line.startsWith("#EXTINF:")) {
                int comma = line.lastIndexOf(',');
                pendingName = comma >= 0 ? line.substring(comma + 1).trim() : "Canal";
                pendingLogo = m3uLogo(line);
            } else if (!line.startsWith("#") && (line.startsWith("http://") || line.startsWith("https://"))) {
                String title = (pendingName == null || pendingName.isEmpty())
                        ? ("Canal " + (index + 1)) : pendingName;
                out.add(new Channel("m3u:" + listName + ":" + index, title, "M3U", COL_CUSTOM, line, pendingLogo));
                index++;
                pendingName = null;
                pendingLogo = "";
            }
        }
        return out;
    }

    /** tvg-logo da playlist do usuário (só http(s), como na TV). */
    private static String m3uLogo(String extinf) {
        java.util.regex.Matcher m = java.util.regex.Pattern.compile(
                "(?i)tvg-logo\\s*=\\s*(?:\"([^\"]*)\"|'([^']*)'|([^\\s]+))")
                .matcher(extinf);
        if (!m.find()) return "";
        String logo = m.group(1) != null ? m.group(1)
                : m.group(2) != null ? m.group(2) : m.group(3);
        return logo != null && (logo.startsWith("https://")
                || logo.startsWith("http://")) ? logo : "";
    }

    static List<String> collections() {
        return Arrays.asList(COL_GAULES, COL_TV_ABERTA, COL_MUNDO2,
                COL_FAVORITES, COL_CUSTOM);
    }

    /**
     * Coleções na ordem da tela Canais da TV: Gaules, TV Aberta,
     * Mundo 2, listas por país (na ordem em que chegam, já
     * ordenadas), Favoritos e Minhas Listas.
     */
    static List<String> collections(List<Channel> all) {
        List<String> out = new ArrayList<>();
        out.add(COL_GAULES);
        out.add(COL_TV_ABERTA);
        out.add(COL_MUNDO2);
        for (Channel c : all) {
            if (!out.contains(c.collection)
                    && !COL_FAVORITES.equals(c.collection)
                    && !COL_CUSTOM.equals(c.collection)) {
                out.add(c.collection);
            }
        }
        out.add(COL_FAVORITES);
        out.add(COL_CUSTOM);
        return out;
    }

    /** Ids da reserva offline antiga -> id do catálogo da TV. */
    private static final Map<String, String> LEGACY_IDS = new LinkedHashMap<>();
    static {
        LEGACY_IDS.put("BR:Canal Educacao", "BR:Canal Educação");
        LEGACY_IDS.put("BR:VEJA Mais", "BR:VEJA Mais TV");
        LEGACY_IDS.put("AR:Mercurio", "AR:Mercurio Noticias");
        LEGACY_IDS.put("BO:UMSA TVU", "BO:UMSA TVU LP");
        LEGACY_IDS.put("BO:TV Latina", "BO:TV Latina Bolivia");
        LEGACY_IDS.put("BO:Mega Amazonia", "BO:Mega TV Amazonia");
        LEGACY_IDS.put("CL:Puranoticia", "CL:Puranoticia TV");
        LEGACY_IDS.put("CL:Canal 13", "CL:Canal 13 Chile");
        LEGACY_IDS.put("CR:Repretel 6", "CR:Repretel Canal 6");
        LEGACY_IDS.put("CR:Repretel 11", "CR:Repretel Canal 11");
        LEGACY_IDS.put("CR:Repretel 2", "CR:Repretel Canal 2");
        LEGACY_IDS.put("CR:Repretel 4", "CR:Repretel Canal 4");
        LEGACY_IDS.put("CR:Norte Info", "CR:Norte Informativo Live");
        LEGACY_IDS.put("CU:Prensa Latina", "CU:Prensa Latina TV");
        LEGACY_IDS.put("EC:Canal Sur", "EC:Canal Sur Ecuador");
        LEGACY_IDS.put("SV:RTV 57", "SV:RTV Canal 57");
        LEGACY_IDS.put("SV:Megavision 21", "SV:Megavision Canal 21");
        LEGACY_IDS.put("SV:Canal 11", "SV:Canal 11 TuTV");
        LEGACY_IDS.put("SV:Asamblea", "SV:Asamblea Legislativa");
        LEGACY_IDS.put("GT:World TV", "GT:World TV Guatemala");
        LEGACY_IDS.put("GT:Multivision 3", "GT:Multivision Canal 3");
        LEGACY_IDS.put("GT:MAS TV", "GT:MAS TV Guatemala");
        LEGACY_IDS.put("GT:Canal 13", "GT:Canal 13 Esquipulas");
        LEGACY_IDS.put("GT:Sol TV", "GT:Sol TV Guatemala");
        LEGACY_IDS.put("HN:TSi", "HN:TSi Noticias");
        LEGACY_IDS.put("HN:VTV", "HN:VTV Honduras");
        LEGACY_IDS.put("HN:Mas Noticias", "HN:Mas Noticias TV");
        LEGACY_IDS.put("MX:ADN 40", "MX:adn Noticias");
        LEGACY_IDS.put("MX:PSN", "MX:PSN Noticias");
        LEGACY_IDS.put("NI:Canal 10", "NI:Canal 10 Nicaragua");
        LEGACY_IDS.put("PY:A24 PY", "PY:A24 Paraguay");
        LEGACY_IDS.put("PY:Mega TV", "PY:Mega TV Paraguay");
        LEGACY_IDS.put("PY:America PY", "PY:América Paraguay");
        LEGACY_IDS.put("PE:Latina 24-7", "PE:Latina Noticias 24-7");
        LEGACY_IDS.put("PE:VNP", "PE:VNP Noticias");
        LEGACY_IDS.put("UY:Canal Once", "UY:Canal Once Plus");
        LEGACY_IDS.put("VE:Globovision", "VE:Globovision Live");
        LEGACY_IDS.put("VE:UN24", "VE:UN24 Noticias");
        LEGACY_IDS.put("PT:RTP Noticias", "PT:RTP Noticias Live");
        LEGACY_IDS.put("PT:RTP Africa", "PT:RTP África");
        LEGACY_IDS.put("MZ:TVM Int", "MZ:TVM Internacional");
        LEGACY_IDS.put("SR:Trishul", "SR:Trishul TV");
    }

    static String canonicalId(String id) {
        if (id == null) return "";
        String mapped = LEGACY_IDS.get(id);
        return mapped != null ? mapped : id;
    }

    /**
     * Lista do deslize, igual às setas da TV: fica na mesma lista
     * do canal tocando — Gaules cicla só os 3 Gaules (Kick ->
     * Gaules YouTube -> Gaules 1 YouTube), Mundo 2 só com Mundo 2,
     * TV Aberta só com TV Aberta, país só com o país.
     */
    static List<Channel> swipeCycle(List<Channel> all, Channel current) {
        List<Channel> out = new ArrayList<>();
        if (current == null) return out;
        for (Channel c : all) {
            if (current.collection.equals(c.collection)) out.add(c);
        }
        return out;
    }

    /** Próximo do ciclo com volta completa nos dois sentidos. */
    static Channel nextInCycle(List<Channel> cycle, Channel current,
                               int step) {
        if (cycle == null || cycle.size() <= 1 || current == null) {
            return null;
        }
        int index = -1;
        for (int i = 0; i < cycle.size(); i++) {
            if (cycle.get(i).id.equals(current.id)) { index = i; break; }
        }
        if (index < 0) return null;
        return cycle.get(Math.floorMod(
                index + (step < 0 ? -1 : 1), cycle.size()));
    }

    static List<Channel> filter(List<Channel> all, String collection, java.util.Set<String> favIds, String query) {
        String q = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        Map<String, Channel> out = new LinkedHashMap<>();
        for (Channel c : all) {
            boolean matchesCol = COL_FAVORITES.equals(collection)
                    ? favIds.contains(c.id)
                    : collection.equals(c.collection);
            if (!matchesCol) continue;
            if (!q.isEmpty()) {
                String hay = (c.name + " " + c.country).toLowerCase(Locale.ROOT);
                if (!hay.contains(q)) continue;
            }
            out.put(c.id, c);
        }
        return new ArrayList<>(out.values());
    }
}
