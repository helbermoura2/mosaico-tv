package br.com.mosaicotv;

import java.util.Locale;
import java.util.MissingResourceException;

/** Human-readable identification of what is actually playing: resolution
 * badge (SD/HD/Full HD/4K) with the real size, video codec and audio
 * codec with channel layout. Pure string logic over the selected
 * track formats, kept separate so it can be unit tested. */
final class StreamInfo {
    private StreamInfo() {
    }

    static String codecName(String mimeType) {
        if (mimeType == null) return "";
        switch (mimeType.toLowerCase(Locale.ROOT)) {
            case "video/avc": return "H.264";
            case "video/hevc": return "H.265";
            case "video/av01": return "AV1";
            case "video/x-vnd.on2.vp9": return "VP9";
            case "video/x-vnd.on2.vp8": return "VP8";
            case "video/mpeg2": return "MPEG-2";
            case "video/mpeg": return "MPEG-1";
            case "video/mp4v-es": return "MPEG-4";
            case "video/3gpp": return "H.263";
            case "audio/mp4a-latm": return "AAC";
            case "audio/ac3": return "AC-3";
            case "audio/eac3": return "E-AC-3";
            case "audio/eac3-joc": return "E-AC-3 Atmos";
            case "audio/ac4": return "AC-4";
            case "audio/vnd.dts": return "DTS";
            case "audio/vnd.dts.hd": return "DTS-HD";
            case "audio/true-hd": return "TrueHD";
            case "audio/mpeg-l2": return "MP2";
            case "audio/mpeg-l1": return "MP1";
            case "audio/mpeg": return "MP3";
            case "audio/opus": return "Opus";
            case "audio/vorbis": return "Vorbis";
            case "audio/flac": return "FLAC";
            case "audio/alac": return "ALAC";
            case "audio/amr-wb": return "AMR-WB";
            case "audio/3gpp": return "AMR";
            case "audio/g711-mlaw":
            case "audio/g711-alaw": return "G.711";
            case "audio/raw": return "PCM";
            default:
                int slash = mimeType.indexOf('/');
                String tail = slash >= 0 ? mimeType.substring(slash + 1) : mimeType;
                return tail.toUpperCase(Locale.ROOT);
        }
    }

    /** Badge from the larger dimension so 4:3 and letterboxed streams
     * are not mislabelled: SD up to 576p class, HD 720p, Full HD 1080p
     * class (1440p included), 4K only from 2160p class. The real size
     * is always shown next to the badge. */
    static String resolutionBadge(int width, int height) {
        int lines = Math.max(height, width * 9 / 16);
        if (lines <= 0) return "";
        if (lines >= 1800) return "4K";
        if (lines >= 900) return "Full HD";
        if (lines >= 600) return "HD";
        return "SD";
    }

    static String channelsLabel(int channelCount) {
        switch (channelCount) {
            case 1: return "1.0";
            case 2: return "2.0";
            case 3: return "2.1";
            case 6: return "5.1";
            case 8: return "7.1";
            default: return channelCount > 0 ? channelCount + " canais" : "";
        }
    }

    static String languageLabel(String language) {
        if (language == null) return "";
        String code = language.trim().toLowerCase(Locale.ROOT).replace('_', '-');
        int dash = code.indexOf('-');
        if (dash >= 0) code = code.substring(0, dash);
        if (code.isEmpty() || code.equals("und") || code.equals("zxx")) return "";
        // Track metadata carries ISO 639-2 alpha-3 codes ("por", "eng"),
        // but Locale only resolves a display name for the alpha-2 code
        // when a language has both: new Locale("por") displays as "por"
        // itself, never "português". Convert alpha-3 to alpha-2 first.
        String alpha2 = alpha2Language(code);
        String name = new Locale(alpha2)
                .getDisplayLanguage(Locale.forLanguageTag("pt-BR"));
        if (name.isEmpty() || name.equalsIgnoreCase(alpha2))
            return code.toUpperCase(Locale.ROOT);
        return name.substring(0, 1).toUpperCase(Locale.forLanguageTag("pt-BR")) + name.substring(1);
    }

    /** ISO 639-2 alpha-3 ("por") to alpha-2 ("pt"); alpha-2 and codes
     * with no alpha-2 equivalent pass through unchanged. The
     * bibliographic alpha-3 variants common in stream metadata
     * ("ger", "fre", ...) are mapped to their terminology form first,
     * which is the form Locale.getISO3Language() reports. */
    private static String alpha2Language(String code) {
        if (code.length() != 3) return code;
        String terminology;
        switch (code) {
            case "alb": terminology = "sqi"; break;
            case "arm": terminology = "hye"; break;
            case "baq": terminology = "eus"; break;
            case "bur": terminology = "mya"; break;
            case "chi": terminology = "zho"; break;
            case "cze": terminology = "ces"; break;
            case "dut": terminology = "nld"; break;
            case "fre": terminology = "fra"; break;
            case "geo": terminology = "kat"; break;
            case "ger": terminology = "deu"; break;
            case "gre": terminology = "ell"; break;
            case "ice": terminology = "isl"; break;
            case "mac": terminology = "mkd"; break;
            case "mao": terminology = "mri"; break;
            case "may": terminology = "msa"; break;
            case "per": terminology = "fas"; break;
            case "rum": terminology = "ron"; break;
            case "slo": terminology = "slk"; break;
            case "tib": terminology = "bod"; break;
            case "wel": terminology = "cym"; break;
            default: terminology = code; break;
        }
        for (String iso : Locale.getISOLanguages()) {
            if (iso.length() != 2) continue;
            try {
                if (terminology.equals(new Locale(iso).getISO3Language()))
                    return iso;
            } catch (MissingResourceException ignored) {
                // No alpha-3 code for this alpha-2; keep looking.
            }
        }
        return code;
    }

    /** "Full HD 1920×1080 · H.264 · AAC 2.0". Any piece may be missing
     * (audio-only channel, format not loaded yet); missing pieces are
     * simply left out instead of guessed. When audio tracks exist but
     * none can be decoded, the audio piece becomes an explicit warning
     * instead of silence: "Áudio AC-3 sem suporte nesta TV". */
    static String describe(int videoWidth, int videoHeight, String videoMime,
                           String audioMime, int audioChannels, String audioLanguage,
                           boolean hasAudioTrack, boolean audioSupported) {
        StringBuilder out = new StringBuilder();
        if (videoWidth > 0 && videoHeight > 0) {
            append(out, resolutionBadge(videoWidth, videoHeight)
                    + " " + videoWidth + "×" + videoHeight);
        }
        append(out, codecName(videoMime));
        if (hasAudioTrack && !audioSupported) {
            String codec = codecName(audioMime);
            append(out, codec.isEmpty() ? "Áudio sem suporte nesta TV"
                    : "Áudio " + codec + " sem suporte nesta TV");
        } else if (audioMime != null && !audioMime.isEmpty()) {
            String audio = codecName(audioMime);
            String channels = channelsLabel(audioChannels);
            if (!channels.isEmpty()) audio += " " + channels;
            String language = languageLabel(audioLanguage);
            if (!language.isEmpty() && !language.equalsIgnoreCase("Português"))
                audio += " (" + language + ")";
            append(out, audio);
        }
        return out.toString();
    }

    private static void append(StringBuilder out, String piece) {
        if (piece == null || piece.isEmpty()) return;
        if (out.length() > 0) out.append("  ·  ");
        out.append(piece);
    }
}
