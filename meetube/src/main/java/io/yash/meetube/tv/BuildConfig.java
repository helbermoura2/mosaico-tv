package io.yash.meetube.tv;

// Constantes que o build upstream gerava (build.gradle.kts standard do
// MeeTube TV 2.1.1), vendorizadas como fonte no modulo embutido.
final class BuildConfig {
    static final boolean DEBUG = false;
    static final boolean LEGACY = false;
    static final String EXTRA = "io.yash.meetube.tv.NativeVideo";
    static final String USER_AGENT =
            "LG Browser/8.00.00 (webOS.TV-2017), _TV_O18/06.00.25 (LG, OLED55C7V-Z, wired)";
    static final String SPEECH_LANGUAGE = "";
    static final String SPEECH_PROMPT = "Say what you are looking for";
    private BuildConfig() {}
}
