package br.com.mosaicotv;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Curadoria verificada da lista "Mundo 2" (América do Sul, América Central,
 * México e países de língua portuguesa — prioridade para canais de notícias,
 * sem canais religiosos):
 * - Remove canais mortos/offline e religiosos herdados do catálogo remoto.
 * - Repara no lugar 12 emissoras existentes injetando HLS HTTPS direto
 *   verificado (evitando fila/anti-robô do YouTube no mosaico).
 * - Adiciona 79 canais com streams HTTPS HLS (.m3u8) verificados ao vivo
 *   para garantir 5+ canais funcionando por país sempre que há oferta pública.
 */
final class Mundo2Channels {

    private Mundo2Channels() {}

    /** Canais religiosos ou offline/quebrados na auditoria da Mundo 2. */
    static final Set<String> REMOVED_IDS = Collections.unmodifiableSet(new HashSet<>(Arrays.asList(
            // Religiosos
            "MZ:TV Maná",
            "BZ:Guadalupe Media",
            // HLS quebrado sem substituição no mesmo id
            "CU:Cubavisión Internacional",
            "PT:RTP2",
            "PT:RTP Memória",
            // Canais YouTube persistentemente sem live ativa (substituídos por HLS ao vivo)
            "AO:TV Girassol",
            "AR:Infobae",
            "BO:Cadena A",
            "BR:TV Senado",
            "BR:Jovem Pan News",
            "BR:Band Jornalismo",
            "BZ:News 5 Belize",
            "CL:La Red",
            "CO:RTVC Noticias",
            "CO:Canal Capital",
            "CR:Teletica",
            "CR:Quince UCR",
            "EC:RTS",
            "EC:Gamavisión",
            "GF:Guyane La 1ère",
            "GT:Guatevisión",
            "GT:TV Azteca Guate",
            "GT:Canal 3 Guatemala",
            "GY:NCN Guyana",
            "GY:News Room Guyana",
            "GY:DPI Guyana",
            "HN:Televicentro Noticias",
            "HN:Canal 11",
            "HN:Diario La Prensa",
            "HN:GO TV",
            "MX:Canal 22",
            "NI:La Prensa Nicaragua",
            "NI:Viva Nicaragua",
            "NI:100 Noticias",
            "NI:Canal 6 Nicaragua",
            "NI:Vos TV",
            "PA:ECO TV",
            "PA:TVN Noticias",
            "PA:TVN Panamá",
            "PA:TVMAX",
            "PA:SERTV",
            "PY:La Tele",
            "PY:GEN",
            "SR:ATV Suriname",
            "SR:STVS",
            "SV:Canal 12",
            "UY:Canal 10",
            "UY:Teledoce",
            "UY:Carve Deportiva",
            "VE:Televen",
            "VE:Venevisión",
            "VE:Noticias Venevisión",
            "VE:TVes"
    )));

    /**
     * Reparos no lugar: mantém o id estável do catálogo (preservando favoritos)
     * e aponta diretamente para o stream HTTPS HLS verificado ao vivo.
     */
    static final Map<String, String> REPAIRED_HLS;
    static {
        Map<String, String> map = new HashMap<>();
        map.put("AR:Canal 26", "https://stream-gtlc.telecentro.net.ar/hls/canal26hls/main.m3u8");
        map.put("BR:Canal Gov", "https://canalgov-stream.ebc.com.br/index.m3u8");
        map.put("BR:SBT News", "https://dai.google.com/linear/hls/event/1XSOdtQ0SH2G8OEmEfGgjQ/master.m3u8");
        map.put("BR:Record News", "https://jmp2.uk/plu-6102e04e9ab1db0007a980a1.m3u8");
        map.put("CL:UCV TV", "https://unlimited1-cl-isp.dps.live/ucvtv2/ucvtv2.smil/playlist.m3u8");
        map.put("EC:Ecuador TV", "https://video-eu1.streamerr.co/hls/s64029a8fdf/live.m3u8");
        map.put("MX:adn Noticias", "https://mdstrm.com/live-stream-playlist/60b578b060947317de7b57ac.m3u8");
        map.put("NI:TN8", "https://streamingcws30.com/tn8/videotn8/playlist.m3u8");
        map.put("NI:Canal 10 Nicaragua", "https://ddycmnicl95kp.cloudfront.net/live/ja5k3h31wv9r/master.m3u8");
        map.put("PT:Porto Canal", "https://pull-live-156-1.global.ssl.fastly.net/pc5865dc25400thmb-ea6bf03b14fa318f7133/smil:pc1-jhrgyuoqe5865db-68tkgb14fa318f7133f03.smil/playlist.m3u8");
        map.put("PT:RTP Açores", "https://streaming-live.rtp.pt/liverepeater/smil:rtpacores.smil/playlist.m3u8");
        map.put("PY:América Paraguay", "https://america-live.argosworkspace.com/america/index.m3u8");
        REPAIRED_HLS = Collections.unmodifiableMap(map);
    }

    private static NewsCatalog.Entry hls(String id, String name, String country, String url) {
        return new NewsCatalog.Entry(
                id, name, country, "", "",
                Collections.singletonList(url),
                false, true, false, "", false);
    }

    /** Canais verificados ao vivo em HTTPS HLS (notícias primeiro, sem religiosos). */
    static final List<NewsCatalog.Entry> EXTRA_CHANNELS = Collections.unmodifiableList(Arrays.asList(
            // Argentina (AR)
            hls("AR:A24 Live", "A24", "AR", "https://g1.proy-hor.transport.edge-access.net/a15/ngrp:a24-100056_all/Playlist.m3u8"),
            hls("AR:24-7 Noticias", "24/7 Canal de Noticias", "AR", "https://panel.host-live.com:19360/cn247tv/cn247tv.m3u8"),
            hls("AR:CNM Noticias", "CNM Noticias", "AR", "https://vivo.solumedia.com:19360/moreno953/moreno953.m3u8"),
            hls("AR:Mercurio Noticias", "Mercurio Noticias", "AR", "https://videostream.shockmedia.com.ar/hls/mercuriotv/mercuriotv.m3u8"),

            // Bolívia (BO)
            hls("BO:Unitel Tarija", "Unitel Tarija", "BO", "https://edge.enhdtv.com/global/index.m3u8"),
            hls("BO:UMSA TVU LP", "UMSA TVU La Paz", "BO", "https://edge.enhdtv.com/8190/index.m3u8"),
            hls("BO:TV Latina Bolivia", "TV Latina", "BO", "https://castv10.plugstreaming.com:19360/redtv/redtv.m3u8"),
            hls("BO:Mega TV Amazonia", "Radio Mega TV Amazonia", "BO", "https://ares.disfrutaenlared.com:1936/megatv/megatv/playlist.m3u8"),
            hls("BO:AYNI TV", "AYNI TV", "BO", "https://edge.enhdtv.com/aynitv/index.m3u8"),
            hls("BO:Delta TV", "Delta TV", "BO", "https://st.deltaboliviainstitucion.org:3778/hybrid/play.m3u8"),

            // Brasil (BR)
            hls("BR:BMC News", "BM&C News", "BR", "https://jmp2.uk/plu-666c9c60a7efd40008f552f0.m3u8"),
            hls("BR:VEJA Mais TV", "VEJA+ TV", "BR", "https://gpa-vja.otteravision.com/gpa/vja/vja.m3u8"),
            hls("BR:Aratu On", "Aratu On", "BR", "https://cdn.live.br1.jmvstream.com/w/LVW-9359/LVW9359_XSyReL0QVf/playlist.m3u8"),
            hls("BR:J3NEWS TV", "J3NEWS TV", "BR", "https://video01.brascast.com/d92ebb4f/d92ebb4f/playlist.m3u8"),

            // Chile (CL)
            hls("CL:T13 En Vivo", "T13 En Vivo", "CL", "https://redirector.dps.live/hls/t13/playlist.m3u8"),
            hls("CL:ADN TV", "ADN TV", "CL", "https://redirector.rudo.video/hls-video/931b584451fa6dd1313ee66efbfd5802e3f3bcea/adntv/adntv.smil/playlist.m3u8"),
            hls("CL:Puranoticia TV", "Puranoticia TV", "CL", "https://pnt.janusmedia.tv/hls/pnt.m3u8"),
            hls("CL:Canal 13 Chile", "Canal 13", "CL", "https://redirector.dps.live/hls/13cl/playlist.m3u8"),

            // Colômbia (CO)
            hls("CO:NTN24 Live", "NTN24", "CO", "https://stream1.bitred.cl/ntn24/index.m3u8"),
            hls("CO:Noticiero 90 Minutos", "Noticiero 90 Minutos", "CO", "https://play.cdn.enetres.net/621B146D29C541AFB1507809F038F471021/021/playlist.m3u8"),
            hls("CO:Red Mas", "Red+ Noticias", "CO", "https://inforedvos.lcdn.claro.net.co/Content/HLS_HLS_DIR/Live/channel(REDMASHDWEB)/master.m3u8"),
            hls("CO:Momento24", "Momento24", "CO", "https://backupmaxmedia.hvmultiplay.com/hls/stream2/momento24.m3u8"),
            hls("CO:Blu Radio", "Blu Radio", "CO", "https://mdstrm.com/live-stream-playlist/58d1921a72e2b22e2905e493.m3u8"),

            // Equador (EC)
            hls("EC:Ecuavisa Guayaquil", "Ecuavisa Guayaquil", "EC", "https://dai.google.com/linear/hls/event/GyPkTVDZSXGhpOvxPK7m2g/master.m3u8"),
            hls("EC:Ecotel TV Live", "Ecotel TV", "EC", "https://ecoteltv.streamseguro.com:5443/LiveApp/streams/streaming.m3u8"),
            hls("EC:Canal Sur Ecuador", "Canal Sur", "EC", "https://canalsur.streamseguro.com/hls/canalsur-master.m3u8"),
            hls("EC:Milenium Tvi", "Milenium Tvi", "EC", "https://app.viloud.tv/hls/channel/c8984eee3163b175a0c725860f53749d.m3u8"),

            // Paraguai (PY)
            hls("PY:A24 Paraguay", "A24 Paraguay", "PY", "https://a24-live.argosworkspace.com/a24/index.m3u8"),
            hls("PY:Mega TV Paraguay", "Mega TV", "PY", "https://www.desde-paraguay.com/mega.m3u8"),
            hls("PY:Paraguay TV Live", "Paraguay TV", "PY", "https://stream.paraguaytv.gov.py/memfs/bbe36fed-9b49-4d1d-adaa-4bd6d1b2e386.m3u8"),
            hls("PY:Canal 5 TV Max", "Canal 5 TV Max", "PY", "https://tvmaxsa.com.py/hls/FB-430927919930380-0-AbzjnbAzAIR0NaFg.m3u8"),

            // Peru (PE)
            hls("PE:Latina Noticias 24-7", "Latina Noticias 24/7", "PE", "https://dai.google.com/linear/hls/event/oYQGDqEGTmGdHE_fz9oLlg/master.m3u8"),
            hls("PE:Qosqo Times", "Qosqo Times", "PE", "https://live-evg5.tv360.bitel.com.pe/bitel/qosqo/playlist.m3u8"),
            hls("PE:VNP Noticias", "VNP Noticias", "PE", "https://videoserver.tmcreativos.com:19360/visionnoticias/visionnoticias.m3u8"),
            hls("PE:Radio Uno Tacna", "Radio Uno Tacna", "PE", "https://live-evg7.tv360.bitel.com.pe/bitel/radiounotv/playlist.m3u8"),

            // Uruguai (UY)
            hls("UY:TELE 6", "TELE 6", "UY", "https://183.giatvcdn.com/ssh101/ssh101/tele6/playlist.m3u8"),
            hls("UY:Canal Once Plus", "Canal Once Plus", "UY", "https://5e50264bd6766.streamlock.net/canal11ury/videocanal11ury/playlist.m3u8"),
            hls("UY:Canal ALMA", "Canal ALMA", "UY", "https://stmv1.voxtvhd.com.br/canalalmatv/canalalmatv/playlist.m3u8"),
            hls("UY:Desde El Sur TV", "Desde El Sur TV", "UY", "https://stmv.gmpro.top/surtv/surtv/playlist.m3u8"),

            // Venezuela (VE)
            hls("VE:Globovision Live", "Globovisión", "VE", "https://59d39900ebfb8.streamlock.net/globo-720p/globo-720p/playlist.m3u8"),
            hls("VE:Telesur HD", "Telesur HD", "VE", "https://mblesmain01.telesur.ultrabase.net/mbliveMain/hd/playlist.m3u8"),
            hls("VE:Canal I", "Canal I", "VE", "https://streaming.canal-i.com/canal-i/live/master.m3u8"),
            hls("VE:UN24 Noticias", "UN24", "VE", "https://59d39900ebfb8.streamlock.net/untv-720/untv-720/playlist.m3u8"),
            hls("VE:TVM para ti", "TVM para ti", "VE", "https://streamtv.intervenhosting.net:3529/live/tvmparatilive.m3u8"),

            // Guiana, Guiana Francesa e Suriname (GY, GF, SR)
            hls("GY:HGPTV", "HGPTV", "GY", "https://cdn-us-east-prod-ingest-infra-dacast-com.akamaized.net/8424fb7f-99a9-87ae-3861-f0620849d11c/source/index.m3u8"),
            hls("GY:MTV Guyana Live", "MTV Guyana", "GY", "https://stream.mtvgy.com/mtvguyana/index.fmp4.m3u8"),
            hls("GF:Tele Peyi", "Télé Péyi", "GF", "https://edge20.vedge.infomaniak.com/livecast/ik:33dm06/manifest.m3u8"),
            hls("SR:Trishul TV", "Trishul Broadcasting", "SR", "https://live.suricloud.com/hls/tbntv/index.m3u8"),

            // México (MX)
            hls("MX:Estrella News", "Estrella News", "MX", "https://estrella-news-oando.amagi.tv/playlist.m3u8"),
            hls("MX:AMX Noticias", "AMX Noticias", "MX", "https://5e50264bd6766.streamlock.net/mexiquense2/videomexiquense2/playlist.m3u8"),
            hls("MX:PSN Noticias", "PSN Noticias", "MX", "https://srspsn.live/live/livestream.m3u8"),

            // Costa Rica (CR)
            hls("CR:Norte Informativo Live", "Norte Informativo TV", "CR", "https://videohd.live:19360/8076/8076.m3u8"),

            // El Salvador (SV)
            hls("SV:RTV Canal 57", "RTV Canal 57", "SV", "https://stream.giostreaming.app/rtvcanal57/rtvcanal57.m3u8"),
            hls("SV:Megavision Canal 21", "Megavisión Canal 21", "SV", "https://mgvchannel21-ioriver-cdn.encoders.immergo.tv/master.m3u8"),
            hls("SV:Canal 11 TuTV", "Canal 11 TuTV", "SV", "https://stream.giostreaming.app/canal11/canal11.m3u8"),
            hls("SV:Canal TRV", "Canal TRV", "SV", "https://stream.ontvmx.com/ontv/CNMLXR0Z6FPtGdjcI4/playlist.m3u8"),
            hls("SV:Asamblea Legislativa", "Asamblea Legislativa SV", "SV", "https://streaming.asamblea.gob.sv/hls/plenariahd.m3u8"),
            hls("SV:Canal 3 El Salvador", "Canal 3 Impresionante", "SV", "https://cloud2.streaminglivehd.com:2020/hls/8036/8036.m3u8"),

            // Guatemala (GT)
            hls("GT:World TV Guatemala", "World TV Guatemala", "GT", "https://183.giatvcdn.com/giatv/giatv-worldtvgt/worldtvgt/playlist.m3u8"),
            hls("GT:Multivision Canal 3", "Multivisión Canal 3", "GT", "https://stream.digitalgt.com:3136/live/multivisionlive.m3u8"),
            hls("GT:MAS TV Guatemala", "MAS TV", "GT", "https://cdn.streamhispanatv.net:3011/live/mastvgtlive.m3u8"),
            hls("GT:Canal 13 Esquipulas", "Canal 13 Esquipulas", "GT", "https://tv91.hostingnuclear.com:19360/intercable/intercable.m3u8"),
            hls("GT:Sol TV Guatemala", "Sol TV", "GT", "https://cdn.streamhispanatv.net:3409/live/soltvlive.m3u8"),
            hls("GT:Nim TV", "Nim TV", "GT", "https://cdn.streamhispanatv.net:3210/live/nimtvgtlive.m3u8"),

            // Honduras (HN)
            hls("HN:TSi Noticias", "TSi Noticias", "HN", "https://streaming.onnethn.com/TSI/index.m3u8"),
            hls("HN:VTV Honduras", "VTV", "HN", "https://streaming.onnethn.com/VTV/playlist.m3u8"),
            hls("HN:ICN Digital", "ICN Digital", "HN", "https://streaming.icndigital.com/live_output/icn_live_stream_1.m3u8"),
            hls("HN:Mas Noticias TV", "Mas Noticias TV", "HN", "https://www.amixtv.com:8081/mntvh/index.m3u8"),
            hls("HN:Maya TV", "Maya TV", "HN", "https://media.streambrothers.com:19360/8036/8036.m3u8"),
            hls("HN:RCV TV", "RCV TV", "HN", "https://59d39900ebfb8.streamlock.net/rcv/rcv/playlist.m3u8"),

            // Panamá (PA)
            hls("PA:Radio Ancon", "Radio Ancón", "PA", "https://www.streaming507.net:19360/anconvideo/anconvideo.m3u8"),
            hls("PA:Dreiko TV", "Dreiko TV", "PA", "https://cloudvideo.servers10.com:8081/8020/index.m3u8"),

            // Cuba (CU)
            hls("CU:Prensa Latina TV", "Prensa Latina TV", "CU", "https://eu1.servers10.com:8081/8192/index.m3u8"),
            hls("CU:TV Marti", "Radio y TV Martí", "CU", "https://ocb-ingest.akamaized.net/hls/live/2037032/tvmc01/playlist.m3u8"),

            // Portugal (PT)
            hls("PT:RTP Noticias Live", "RTP Notícias", "PT", "https://streaming-live.rtp.pt/liverepeater/smil:rtpnHD.smil/playlist.m3u8"),
            hls("PT:CNN Portugal Live", "CNN Portugal", "PT", "https://github.com/thomraider12/canaistvpt/raw/main/m3u8s/cnnpt.m3u8"),
            hls("PT:TVI", "TVI", "PT", "https://raw.githubusercontent.com/thomraider12/canaistvpt/main/m3u8s/tvi.m3u8"),

            // Moçambique (MZ)
            hls("MZ:TVM Internacional", "TVM Internacional", "MZ", "https://stream.tvm.co.mz/hls/tvmi/playlist.m3u8"),
            hls("MZ:Televisao Academica", "Televisão Académica", "MZ", "https://stream-hls.castr-cdn.com/696393a1681ed8469d37aba8/live_9fb9b070eeea11f088034b4b9dd1fd84/index.m3u8")
    ));

    /**
     * Aplica a curadoria da lista Mundo 2 sobre o catálogo base sem afetar
     * canais de Internacionais, TV Aberta ou Gaules.
     */
    static List<NewsCatalog.Entry> curate(List<NewsCatalog.Entry> base) {
        List<NewsCatalog.Entry> out = new ArrayList<>();
        Set<String> presentIds = new HashSet<>();
        if (base != null) {
            for (NewsCatalog.Entry e : base) {
                if (e.mundo2 && REMOVED_IDS.contains(e.id)) {
                    continue;
                }
                if (e.mundo2 && REPAIRED_HLS.containsKey(e.id)) {
                    String fixedUrl = REPAIRED_HLS.get(e.id);
                    NewsCatalog.Entry repaired = new NewsCatalog.Entry(
                            e.id, e.name, e.country, e.logo, "",
                            Collections.singletonList(fixedUrl),
                            e.panamericanaEmbed, true, e.tvAberta,
                            e.officialPageUrl, e.tvAbertaCollection);
                    if (presentIds.add(repaired.id)) out.add(repaired);
                    continue;
                }
                if (presentIds.add(e.id)) out.add(e);
            }
        }
        for (NewsCatalog.Entry extra : EXTRA_CHANNELS) {
            if (presentIds.add(extra.id)) out.add(extra);
        }
        // Irã (2027-01-02): cinco oficiais na lista por país,
        // fora do Mundo 2, sem misturar.
        for (NewsCatalog.Entry iran : IranChannels.CHANNELS) {
            if (presentIds.add(iran.id)) out.add(iran);
        }
        return Collections.unmodifiableList(out);
    }
}
