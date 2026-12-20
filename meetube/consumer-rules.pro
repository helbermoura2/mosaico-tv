# Ponte JS do MeeTube: metodos chamados por nome pela pagina.
-keepclassmembers class io.yash.meetube.tv.** {
    @android.webkit.JavascriptInterface <methods>;
}
