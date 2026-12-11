package br.com.mosaicotv;

import java.util.Locale;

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
        String code = language.trim().toLowerCase(Locale.ROOT);
        if (code.isEmpty() || code.equals("und") || code.equals("zxx")) return "";
        String name = new Locale(code).getDisplayLanguage(Locale.forLanguageTag("pt-BR"));
        if (name.isEmpty() || name.equalsIgnoreCase(code)) return code.toUpperCase(Locale.ROOT);
        return name.substring(0, 1).toUpperCase(Locale.forLanguageTag("pt-BR")) + name.substring(1);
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
