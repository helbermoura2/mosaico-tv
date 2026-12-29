package br.com.mosaicotv;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.Base64;

/**
 * TESTE REMOVIVEL: desenho da Alberta inteira na lateral do L.
 * Recorte real dela (voo verde aprovado, corpo/capa/pes inteiros,
 * rosto/roupa fixos) em WebP leve embutido; boca guiada pela fala
 * da Camila, piscada, flutuacao e balanco da capa por codigo.
 * Remover o teste = apagar esta classe + AlbertaTvTest + o hook
 * no ArgosEventPanel. Sem WebView, sem tecla, sem foco.
 */
final class AlbertaTvTestDraw {
    private static Bitmap bitmap;
    private static final Paint PAINT = new Paint(Paint.ANTI_ALIAS_FLAG
            | Paint.FILTER_BITMAP_FLAG);
    private static final RectF DST = new RectF();
    private static final RectF OVAL = new RectF();

    private AlbertaTvTestDraw() {
    }

    private static Bitmap bitmap() {
        if (bitmap == null) {
            byte[] bytes = Base64.decode(IMAGE_B64, Base64.DEFAULT);
            bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.length);
        }
        return bitmap;
    }

    /** Desenha inteira dentro da zona reservada (nunca corta). */
    static void draw(Canvas canvas, float left, float top, float right,
            float bottom, int alpha, long elapsedMs, long durationMs,
            float unit) {
        Bitmap image = bitmap();
        if (image == null || right - left < 40f * unit
                || bottom - top < 80f * unit) return;
        float labelH = 16f * unit;
        float availH = bottom - top - labelH;
        float availW = right - left;
        float scale = Math.min(availW / image.getWidth(),
                availH / image.getHeight());
        float w = image.getWidth() * scale;
        float h = image.getHeight() * scale;
        float cx = (left + right) / 2f;
        float bob = AlbertaTvTest.floatOffset(elapsedMs) * unit;
        float x = cx - w / 2f;
        float y = top + (availH - h) / 2f + bob;
        // Halo dourado premium atras dela, sem fundo sujo no texto.
        PAINT.setStyle(Paint.Style.FILL);
        PAINT.setColor(0xFFC4A16A);
        PAINT.setAlpha(Math.round(alpha * 0.16f));
        OVAL.set(cx - w * 0.42f, y + h * 0.08f,
                cx + w * 0.42f, y + h * 0.96f);
        canvas.drawOval(OVAL, PAINT);
        int save = canvas.save();
        canvas.rotate(AlbertaTvTest.swayDegrees(elapsedMs), cx, y);
        canvas.skew((float) Math.sin(elapsedMs / 840.0) * 0.012f, 0f);
        DST.set(x, y, x + w, y + h);
        PAINT.setAlpha(alpha);
        canvas.drawBitmap(image, null, DST, PAINT);
        // Boca: abertura sobre a boca real dela (fracoes medidas
        // no recorte), guiada pela fala da Camila.
        float mouth = AlbertaTvTest.mouthOpen(elapsedMs, durationMs);
        if (mouth > 0f) {
            float mx = x + w * 0.394f;
            float my = y + h * 0.136f;
            float mw = w * 0.045f;
            float mh = h * 0.012f * mouth + 1f * unit;
            PAINT.setColor(0xFF5E1414);
            PAINT.setAlpha(alpha);
            OVAL.set(mx - mw, my - mh, mx + mw, my + mh);
            canvas.drawOval(OVAL, PAINT);
        }
        // Piscada: palpebras na cor da pele sobre os olhos reais.
        if (AlbertaTvTest.blinking(elapsedMs)) {
            PAINT.setColor(0xFFD9A184);
            PAINT.setAlpha(alpha);
            float ey = y + h * 0.097f;
            float ew = w * 0.028f;
            float eh = h * 0.008f;
            OVAL.set(x + w * 0.365f - ew, ey - eh,
                    x + w * 0.365f + ew, ey + eh);
            canvas.drawOval(OVAL, PAINT);
            OVAL.set(x + w * 0.428f - ew, ey - eh,
                    x + w * 0.428f + ew, ey + eh);
            canvas.drawOval(OVAL, PAINT);
        }
        canvas.restoreToCount(save);
        // Rotulo honesto do teste, abaixo dela, sem cobrir mapa.
        PAINT.setTypeface(android.graphics.Typeface.create(
                "sans-serif-medium", android.graphics.Typeface.NORMAL));
        PAINT.setTextSize(9.5f * unit);
        PAINT.setLetterSpacing(0.08f);
        PAINT.setColor(0xFFF4CD8B);
        PAINT.setAlpha(alpha);
        PAINT.setTextAlign(Paint.Align.CENTER);
        canvas.drawText(AlbertaTvTest.LABEL, cx,
                bottom - 4f * unit, PAINT);
        PAINT.setLetterSpacing(0f);
    }

    private static final String IMAGE_B64 = ""
            + "UklGRvh1AABXRUJQVlA4WAoAAAAQAAAAWwEAgQIAQUxQSN4lAAAB/yckSPD/eGtEpO4jkNtIciR1Zmsg2n+D9e7e/SP6PwFhLaXz"
            + "FSiNO0BKN8wPBrYlpVaOgIVEP4ufYZz0AyVvQ+BEKW84K+2NWnsjL/MVC670Ki28PtB/o79LU3qA8fqCFxDjE0lTS3YUDEti52Rb"
            + "WIk2TuSlFMQZNtP2Q8Z+Mn8NwIOq9c1+R3HQNpIkVcKfdffM1D0AImIC3AndFjZUQ67lGLiJB0K39bOWyP3Fq+sbi3le8s7gLaOa"
            + "ru10VSlE9R9YyKCA6ndwfshpJgFVbgMQIdyanddAKH6gahmohPcB+Upbtm2rbiTtq0huQzYv+1HMzMzMGJScGcwcZtkhg5jhwT3n"
            + "7I+gJ4XHuOerKiImQBdta8vextLe7/vBzyA2M4XxhCrF3MzM3H3HzH3FzMzMUHhyOpXiqnDiGOPYFlv6pZ8/et/nQrIjy/8HlxEx"
            + "Ad5t21bbWtu23scYU1OyLDumWAHHDizmtZLNzHwxMzPzdZ0lnwtlXvRvTJcyLywRMQH4f9YJQHyKAAiAz0IXooBQJBUExqfRQAcC"
            + "oCt+pdpc0IPxeGZ8guRxEd2HVKQ315hfOPmst9Sp76s+IR/O2xnoKFXk6EMLSnnTtdmZo485q73GkfJJ46yfkRcW2m5x49V/zS/y"
            + "HeU5rleu6yDJCj7JopVq/D3PPOKLKmhCc+b3/IaKogJAQkA8qxHaXPXWjVfM6PZz0++FuEfiuTkKHj/3ufO2gCF17VxtxUB2ELvz"
            + "2QJq5w8/1nvfFDCtw2prPLTgjvs4dC6uH3OlYNF69hyWAsF9Z2M8c3ItlEJFt5vaxFuCfcCNcef1kscCRXuPnQ/XuzH2oySNevlF"
            + "PypOlONONcORYH/SS3r6+4uKBYny2mVylGDfRpH7hkxJMULtND1rEtk/cPDjcbhJSPHB5ly5yduhYB/L6FKlOXvGDQsPqunTtSbH"
            + "gv3NRx956tzayBYcFNSnOUwE+1z8UbL1U+lHxYZoZ/a0ibH/aZt1v3rtji00lO+7jsGDSC/p6zujKARZVCjvwsnVDXkggCieOnVs"
            + "5XKC4kKfONAZ4QEVr3ly4dZlA0CKCdGN+ih+UABCfrL1xS+8PFVQOE69NrYPDqjl2d/3G3/BsCNFRHnW7/atPEAAKnWV/L/FEosH"
            + "PfWpmYsJHnAqx3m/OhMVDywvlO/YBw3g+I3h8qXIFgsE3ZobyIOHcGPq1o+KBiiXHgWTkO1X/0dgCgXyyKPxB0aEE8AE/+lrFUiR"
            + "oNzzn4wiTEYbvPJes5sUCKpcok4wKaK3bsii4xQGyjk411u3kwIcL5zjMdewIIBqN8adyQGphRexNNQFgXJPHV4PZHKAg8EZ//AC"
            + "WAhofWA6wGStHOnXkjVKAaB9JzZ2wkh0s+K3HvLyn3LrzmAswokCqjPnX3h8eST5jk7Jm3I2xoLc0re8/d8HKq+RIMja9NTZ+rpB"
            + "fpWUNr9XU4a5jMpxtNLKcZ2SCCawQN341uhmx0oOo2odri5Um43R9uamYCJRli75l5dM/iHk41Cr+nS5Xa75URgJJjNla818+4og"
            + "9wo+tnf4IJJkOxjFIhaTWsbd8MdqnpJjFAFQdojdhYTjPnJSxqNRkIiImliAU+2fbtyx+cWfLpGuK8PE0YM7hlRal0tNNwjDsRVM"
            + "/HjJXnrXZ17RrafmXV1rR6ujin/9JyMq323Pty7UrneGghQUO781PGbyCty6q1muM7JUQd9AUWnPLSsrSEl9+Zb90OQU232vY/Wh"
            + "x6YOlXujE8+VxURxf317W5CWYjdLx93zdTBFZHC9K5w93ljwR+PDF3yRJBr2BmFClRIgZ6eHM2vbSFJJxNok0o2SViIUSeLFi/ZA"
            + "babFlICgt1IfLBwKKQIxYoddZ6rsaWut2Ci8/AOcmj26oJgSIMrnDr7UbpIJAoiMuklsHU+sGSdgqYqA7aZCelIP9BtXX0NakhAI"
            + "rN24vr06qniQcGnolU77vNY/dcQhUwOQ+q3um6WlBD0PIAQ0wXjbQgNJbOhoSi+qC9I13BmqTiz5QblHj7pWRgkQD4PAhiFQrhA7"
            + "LYh0teLcjY1bQY5wvEOHnMgMIiAZR7FEsdAhCAE1JH0+6iwb5EWWDtS7m+PYYFcRQIQABGDlWHVZM1Wo243zDz83y5wg9bPTly+O"
            + "rKhdAAgg2FW1H21ddMk0QbCnv/JLf3krVswH2sdgaCHYQ2qv5XSJtK3U681hY1blAoRrHYfYU7qeP+MGmmlDt37g6d/6AnUuMKOA"
            + "2GPla43dJU1Apzx7JlzMBxDB3pLluu2bXYQiKQJQeZ3kkM4Fe0+/agd3MVYkVai2bWto8oy4LqJdwpsXP1zqmBQBVdKa2Ywkx9D1"
            + "EFoA0nvj1Z+8vxhJmujWo0cXgzyDUsN2LSjRYHVxvTcWpKouja77PvMKRc2eiLqAhJvL77xx407PpIpQo/XiDHhPiswNACt1GwCI"
            + "+tt31ocgUpWUBDPdoVYAqHaoSokCyQkKbsVaiGxf+mC1N/XIMZdpAsBpHjGNKaWgSj4MVe25p9wBEkkCKqUdASCDTTTLB6aHBmlb"
            + "dn53bXu3tHBojdA/0uqsx4HNA9QH5rorBqLssKeaJcc1NnVsfHG7sTdYHm2F9ZaN4u3owKHxSpAHlHvu+EpXAEFvzZmqOUokdaDT"
            + "vNfcuby9PJydl1GwNDz3SP/qIA9At6vjkQBAErGsRZBCMBsO9kq2n3i+QzsIPMcExmX2U878zLYBIJKEbsuLIkkjIMbsnLc5KFed"
            + "llnphqGxYVsz85FVNxEAiYVSNR1FgrSeciQBtINxlCQ2lBozHwFQBDDdXnW6drC0Hoikla6cmlrr2wSuDqP+HWuR+amVSQgY6Y0q"
            + "U9WZ0kYkSGt6hxtGROApG407Npasx+bjjUuBRdILNntnXq5KvG6EaQVSCXYnYiLze3Ofn+kLEN7pL3We+/XtYBQhzYm7WguNrM9S"
            + "VQMiQNyNfbc5p8ZWUm13Gce9bvmQm/GUmj+VXBcI7Oj28MSJSt0YpLlAdthoY/uD949VkeEJUDvVhl0XAIi7tt3UyiK9qQZJLEQS"
            + "E8eDkc8MRyRx5qc9fzQACCQjmW1E4xSzySQfhv1REAy30Wqc8onsThGKmmoqHWKnkYiNejJIMWk1p6N4GIVR2Ee55BLZ3arFyTCg"
            + "198a2B3BUE+Xa9XhlqQVVfbq7Y2k5HuuW1WKCtmcILXnHX+6XuVaZyAAIP0t72h91rs2RlpbzNfuri8mjbJf9jUJyWSuS8eb9mHj"
            + "wIi1VrBrNFR+qTq+FaSXFJsPHwQmEZDI6HQqlUp19umZOLzeiwCxVhRBGW+bqjdfGprUAqXdephEnRHFimQzsOrrkt/wbGJFYEch"
            + "oXxHEaJd7SC06QWbDDddRgkQj5JsRufQXKU62BAIREzw/XeMbjwyN92eOd6YdT5QRlKMMe+fb037sLde2UokiylOt0ulcWStWIiE"
            + "F69ZXTvVbtbbByvTNC7SnXa83ijRrr65HWUya9Y6fsstc73T2zTin655jtNyRlZITWHKAQ5AqplzfH/FSgaLr9yszJbb6sbi5lLC"
            + "UtMpV/yGa8QYahIZUFH0yc85r1xOIJkLNgjHA0ms42mHpFuqtaWbhGPlkVmA2Ok30AuQyU2y+M7mmj15sK0BVsonnhhtRpsDr0rS"
            + "T7/dRRE2m0H6m+HQaEUAuuSXG3EUjUPlUMFJPwsFY4Ti6IwGWBHsqpwzh9evhjFEgiFd15G0KwMp6e2ONe68R2Y0gIAAoHtobutm"
            + "JBCJx3C1Y1POFgEc3e9Z68y4RGYX7C79cbmmYMehV1IE042TUaaTjaEQ2j+uKZntrpKsbTfmXUh/WKo7Ckg16s7Wwg1vbSmtdMMj"
            + "sr8NR+IApLLQdS9JNY0Pbk9CUfA9KoUcaGW7H0VC1aoG3eqpeoIUtzbe6gyurIeGRE6UcRSHdHW9lkSsaKS6RRTFywPkSBMGWyvu"
            + "0ZlzJzzV20Kq01Gt9vB2IDlConjQUQcaxw44OpaUU7peC26NbY6A8OA5rg/6sUCQ9rKxWQ4tciS1e/ZlbA9jgTDtxNy+3faQJ53Z"
            + "djKKRQQgUp/VWtyNTX7wy59+8nKIjKjcp59e/2AQmrygS6XZVoTMqOfmkpvBKMoJqv1k81Io2QHKOXy6dXXF5gI6jXO12wmypFo4"
            + "V39vUYxkP9WcU6OobzIFtONVW1tLNutR6YVTcidIJFvAqT/90K03I5PxnJkmbNQRZE5dKQdB0omzHL3SS49v3+hEyKCOf+YZ+Uk3"
            + "znBOxZ+qh7Egk3L2QHR9FJqsRjXzidl3uqEgs64vf2oBZEZz2080RhZZtv3kpRsiksHI9kHcGSSSaczgFfcUkcXUkYeixUSQbcnP"
            + "H/7ISuaisNa2HUHWtf7/+uf9OHNBO62F2CDrign+8d/uJZlLlT3qGNnXDv/Fv0iMZCxdfu7hD/uSgcRcdj7jI2v5j50eCbIwcebw"
            + "D7s6U2lfi02yEQQ3v3f8kMpSblOPRshIoG1/9fGyw8yUlOZL64EgM9Oce2hBZ6e5T7TXDDK0/MY/+9Wam42IXnnBFWTqc88f95iJ"
            + "yLJntxIIM5RorQBmIYng2i2DTC0C5TqZiGrmWLRowSwFib9z7SFPsg+pjj8xjpG1GT388kqQfQCWSoLsLf7y/1Kl7KMIZjGosfOL"
            + "p8ZktmHZj8Y2iwHlqf/9ukCyjC4/f+F6P6OZ9b/3XsVmm9Jjp0eCjLb2r6/EW0YyjMBzkqxmez+0sphkGCqKRVaD2MeSN02GKc/7"
            + "myOb2WDd77zaomQV98BXZxcNMrzaPvkLRJhRWD/hCzI9Z83/7opkEUKgCWGWA9YXX16wYPYQrRELkfGl/dQHV5E9qQ49FFwyYMaD"
            + "Wf2L/1cyB+k+8qlhhOwf3/qz/w9ZtFY3yIHJ6j94fUZlDkUQuTBcmvq0dpktWPaisVF5ALai7/jIlLr8/ENX+xb5QKrPfbXBTFF6"
            + "/NRQkBcXPv3MZiAZwirXMflBOWs/t26yAzWsIDcI5fbPbQkzQ3nB2xzZ/ADb+ahVQ1Z0D3x1eskgP1I1nv/tp+lkBDaOlwR5kuUj"
            + "Zzd7LrMAIVSEMEcAisnD5xQzAJS2Roh8SZYfme5CUo9y6EJw2YD5ApB60K05TDnSHvvUIETuZO2gywVKygGoNg1yiPaGSaMfSeop"
            + "hTxK3Xr2mWGClNc0CSFBwOqh0rVYpRpZKZULRZJSYeqzh0mmF3SllC8sTUD/5IvSFaQ33RML3VGqgApv3TAppkvPnu4LUlX7+o2b"
            + "SHNdLUUmCxBf57RKLSqIsoRR/unf/Gml0kpXVBARCevOPWyuJjad9PzL7bfipBHYt38YpNX0c40YaWvjt34SSzqJ9ij5hsSw+UQ1"
            + "nUAQElIGdA/9ol+qTTqByL30puSyuOlDElZyj9BJknMtMG3gle04AROHxKjfHPaFqULq8y8Mli1ysGqe6m2KpAqUPv3kyCIPj67f"
            + "2a2M28XSdZCTq+G1i3XFraIpIjnJRs998ryWbeLM1gcbSU5C2N3MBVvUqX72ifdC5Kb9K31lW4TusblYchPbSdfWsj0ApWyOkrB+"
            + "9n4nWwQC5iZQV0/c2S6E5CfI9PQopq2haAU5mtI/vD4K5HZwSioKJUeBVTc/PRtjK6rKsdJiJJKjwOr693/2sFJuAZRmvK3YqjwF"
            + "TB493iu2oWqcKS8ZQc42E2yH+jHPIHcnSLBtYLWjJH9J++iNW5HZoxIAwrylm587+8ZrQZI5lhumlyCHO63yoGeQd6WOPTy+KWD+"
            + "EocC2KxRVGs+2RDkcUGpZMZZA9mejYJcRrqPPr35mmYNqt5OkM/pXni886PMgVpyGuC6Nky5Q24XhUKbUFqwnFJXMV+iIHkOXmXa"
            + "ZIyOayLJa4ReeP5T14JkC76bhDavAZx/+oNXmsBMUR+d3ujkOGhvev76zchMqadPfxgiz3vzj/3q7c7yZLablZHJdbD5aqLIs/CN"
            + "VwskvpqqMkvgiZeUIe0uU+xazVMBpMZHX//IrpYpsLr32XeXpQoITZTLUpUoqkaWKSRp16dj5JeAheQj9ey7P3tYKTNDpRockJPz"
            + "J/cVmWU9tXFuTD/AjMzPzIYlXSCBIrkZrJsDYfAAhtnBRPMiswftgnBBqc/O1yZZQeiEcELbP1sYMisEgwvI4NE794eBeSmIoT87"
            + "3BlKoYLIlfBTpaIKwOmzP75jipV980+9GxUqQfyDP3bRsFQlb/+DgY9CTfSDn3+gUhYpgOUD3wxMhQrJ2l9qAsvVXx82WqpM9/+9"
            + "eL1ioYKNf/hKa6VKcDAxFCsxVWWpsojdQAoVUD38ykeWmoMazCPufu69PgP0fBkn/oAwqOXSHVFtmq71h0RRNdIZ6FfMqIAgpD06"
            + "GcO7as8lS4LgDYCefedn51HpiYJaI9kWOCR3Lp7eV/immjoQDuCTqoS71lwiBQVIEV+AcgQFJcPsYEd9CQSqoJB4dr4xcYXupjNb"
            + "9gmE/nQR4Fhs8tYrra8c8QlpHr1zv1FHgF254Z9pgh4B668sg7iCGCrCKdViE8WTQAmKS1bD1jwBAhYXevTcwxFdFZiUcP6dT+9Z"
            + "mQJkdLiMKNWJpixW/407QaRc0douslTJ+PbDhdClCDTrzYhwak4vnt5XBqca33+8V8KpGaOiXIuwYP1f3HRF56AG9eScDLubudEN"
            + "zSx4hi2PF3443sgbSr9AOLixZ/Aqh6eHl0ujW0h977XbFb2g6McJ4Zg6Xo4Ubmk0eKaN5kMVN0ANvhmaAMeBoGck+BYIinU1tqGU"
            + "KmnX1VKlUKGexBHBMiXjG4ONEGWacdd2BKVaDYpiTaWUq/+bmp4lpixW3NnsRy80MngGpXryl189Mh9BSkZ6Bmjr5x8b0YcOrkzX"
            + "hJ4BSFDCSe/adF1Jz0hwHDNmhHOSKTnRXAvzDtBM6AIKBroGgXq16VCq9eSbPz2vhD5odA5On3juQAmX1KjOAagJnFqZlfQOgE5Y"
            + "rn+0ltM5SDiV7OSX/jNR53Cs3d2OwK1NFP5JoROEQHoHLSidgPBOVqs7h0YfNFH6hsTN/aPgxJqXb47pGgirG/sBHkXL29/55aG5"
            + "Buu7r9+O6gHgaO9wAdAxIN1sqHBSTiaR8E0q4dWiEH5NeCjpxUVFpFxJu5xXpUpk79GtTsoUk0xODmo4pQqDZ0D05I1np+IjaJEJ"
            + "fFMmV48b+tDe2b9tCl0DVIFT7Z7685qAnpFAuI3jwYLw6jjq5WZexRgV3pmoSh8uKjbsKpYpAtVoHFGquXznY1eNXojgG9K/7xNX"
            + "g9BHMS/gnDpoK/g0GR71xTmgKk6g/T3/8Gvz93/4zlSdisXOla3cnAo0JYNXBcBUvAqUg/PXRnQOrTS5oJZXv/j9XXUNajtq1AXA"
            + "Sb2xAOgYCPP1wo2JEK4p3Ts/en1oPoAQ4JuMN56/FunFQcWEKNiE4xCcg4RjSmRwDd9FszExr5LGT750qTT6FEeX39tVg2/SDShC"
            + "BucA3QCgqG+IKt1YsX1tp/QM7e9f79zI7N1vnpqaW1DDva9+tFcvkE69E+GYMt6saoBOdNKbiDkGu/1FFCQniFlBOkYKw0YFfmki"
            + "jgGI1rXRDSTL1TMQ2mEFp4QeXb45pFsQGN97fE+cQOOtr/2koW4B6OqL371fKX2Ak93GgqBboDlcjxVeaaKqDH4BMxXxAtQ0z4WO"
            + "cYk4iHSj3TN/WlP6hXYvfOG5Vtx0/v3bB0K6hXSvffOlzrwgjocZ4ZisRw0u3eh8kisdA6JiRi9QVTXPAEerPrqhZdOMfkGJT/z0"
            + "qyvzAp2PFuYXoG5efnJCL5Zd/cOFufkFklRG+Lnwyw+n6hj/6AeWTzPWXINMyQ1MVcQ1QDOhF2B60Cz8gkDsV0MvtOL6V39YV7cA"
            + "dPP1n1wEoQtQD94711PQLTh7+uW1CZwGi8IAzzQTpuSEBFQsOAZIUbi18a0LB+oYjCcP1tGNNH74uQuF0i2se/VbL7fqBfn+9kDh"
            + "mGF5ujS4pYiaOYZO9iYmblAL5aJ0DNajKPSj8/O//GBqbpFApOQHgteXHle3AEQrGHFDLV/8IzXH0AvHxtf7fpT7S/+EuAWV89Rn"
            + "O19bdOR/5be1Cq8A2JpK1gI3AObiH9TVLURpseJIsH6uq6BT7CQck1oY4JkC0A3EpQqDX1BD4NgZ37q4r05BsHHK3xdH2P/xZy8U"
            + "SpcA9NGvNB+PSj95Y7uvcMvyvLsDzxRRmluAcF4L5bx0CxvaP9OVzi/86oOp+YRd/+HoD39OrmYffO/0WH3CrLzW//UfL5MjMBtn"
            + "rHmEUMVj+0c4N1URj6AkJDI4O2wVDiGDntNyvdGKm1/9QV3dIYnffrU9RW+gNt77uKOgL0gULd+qEv6DRWWAL9rRGzeOt5xJQMBM"
            + "GFzBjL5/takxGW18+9KBuoIyQeRyQsjBjz57rlA6QiIKnBTIG1sDgyOGW6ZRISYlVQyOaG5/o3/SmRyPk14glM4HY01M1BC8AIAY"
            + "4WRRMUcAIJigLLcvrBdOQLEkJqpM//2JPw7EB8REdJ2JAmlvHgmcoN93Wi5lksBE6QO2fPvVuTombiA9QMlTj10LOXkQggeYN4Jn"
            + "XYXJayIO4D20+CMRTF5rXbk5Sr7enU8/YRQnDrW8/sVvb+aWdBKtfGurbgUTmJOtjfrhjAkng17siUtMZCse/exLFwpjqiXxW681"
            + "AGJCc3zx7I4QyWtBgB9Pomj5RjWymNiUaEhfMzS+qxQ/jgxf/+hEyyEmGMDkEQmHpuQ6WvFjxIMfXWtqTHQSIXHsoDMeJgbVZnnG"
            + "uadwIym7LicbaNGSRuztq73V8dDMHZs909Agd5GkcyU45XLS2eiwr0kDk0RbcWK1gqOVLtfUjmE3iZ22Q5lsMjv5+b8ONWGgDh0f"
            + "Xu5Zs/zRxvVxtXbh2ZISid94zTs70yQmPPP7J69PYsqwPResB9b2Ngaroe/PHXIpMMsfOY6jMPmlHO83c6YLFGAFEAtjx6Nbz5WV"
            + "WPPTnx0aSArARvW9OVKWEAACoRmMrpZJCIKhpWDykzZ4uDlLmnsUWImpAIgVQSqa1P/+36aACQRABCnL2VE7I9xazcjgVTUrM0HK"
            + "EpJi2jn5u7slE0aQ5tr+0/evF8Z0cWAkvaCzcR4CUlXVDznLHZteVFXRRCH0oU9XvveBFUkrQEdHfU0TANU5vdEzRGrL7PTn/jbU"
            + "VPGqehCJpBfze6euzy1V6MPETDFAojKkCghBytNUkgUAJc1ItqvXB5JXdNmNxja9YJONb/6rbQcy+cQKlEoZ5c41tteNTS8wWOs9"
            + "Mq/ASSe9PqBaFQFTBHqqPNi2SHPB9GePaE46DX/0gwBTXzjtUlR6sPzwwZuXIptmcOY/NSfEhDdz9cMElbMzmlqr9HAPtjZXE0k1"
            + "MPjOJciEC2KM2P6by25l4dEa0wJwtYmR7jJ85z8tn1UTDpaA3X71I6986JmmmxqEEJJukCQ8/aUEnGQ6N36JsKM4sYOOOjGdFtHN"
            + "zty0k3IQzF/Y8tUEY9EaTtc0xNhR9+b39RfOOSAnmbW7mN7PXjrqIu2VM3u+crrMyYU4CBpVApDEjDaSkosINb2DEynYMrJDJDQu"
            + "Uw+m3+k9MslseufOcWcHIBJ3Xrkit9ynm0oAcPLY5NY31+wOVT+hkAFNb/PIr2w6+48rw6LRd4i7yuiddbtZebwKC1CDE0ZsuHWp"
            + "J7v4DjKh8Mzp13v7T4UrAprwHiCJhRktLa+sBcY55E8YSS6/2zjqqB0gswGgll47Or3vylm5KiBxr0IRu/7jq7eXA/HPVDUnShy/"
            + "+9Npl9xNsgLR+gXY2Fd56+DO+bquCoT3AgFggiSObZIkUa2kXWYjvNlpzJSIzGmJ/3OzYfbPq+W1c9956+fjuBJEwB6KtaZ359Zb"
            + "a0dn/KrOggji7rcvH3GRRSlbLz0T7BeBDD+6+sHFD5e3kn1gY3ERnu+fktZ/4qJfDo2IPGgyGpnEhInLTALI4Q9fkX0Ca1d/8MOV"
            + "/mt///9s2/s33OA0WRGAwdXloL0TwT5oNrn40/6gekIhu16Tz1X0/oDt3bgxiK698tYI91mIUU+aBCujKarnPlsPg4QPkki8fHMc"
            + "eQ4yK5WcPv16DyL7gBBjxY62B4ncJ8BsXsZxwxIF0KsPv/qv/9VbVh6guDPUnucrZheIVUvfPT5HcHkARESC3tDcN7Gr79JVLgFE"
            + "iqv/4q//nc4Z8oEx8Xq/VPUVkWUJHPrDT2juDwB0S77G/Y8j3H8mve3hC48tmQcl6kTDeKqmkXFFnfr9Z0VhVVXryKyr7p/YfQAx"
            + "cVJ6/xsV/UBIsvXeoBdPaWReffK3H3ErXJlyq6owMYlu8xeXrNyL3I33R0a97pLVjkL2ZW3h9TtNrChV69Csw/slAPcJxLZqX1ul"
            + "3APsLkruj0ne/c6ttdoUkYnjG4+8oLgaYGW6pnCfmSRac58A7F979gwIEQA0EXbXWi/BRsHV1+/0PIVsrJ1n9BsTWxGvUtL3Sczq"
            + "Sv2Ys39U9YWNixAQgF35YdcCcPzGY4eqs4MfvbltYxBZ2eKnV0erQe2V719y83ZzSu0bCMyr22ch1grMre9umh2V5rPHrLJw63++"
            + "GpVAZGYq+ynDaoo1Ru4TzHavXN9HoE6ef/zylYujUFR1zlUEjET9uG0Vda+urg9AZGjS/QVcDTHBYJTcJ2tXVhoO9rMkpff+7n/+"
            + "Zys98FQJECAZdN9ZvQmtwoZX/s17DSJTk/4vJlcCEvXHcp8g48jB/qZ0NuxlK0JN7JQ43hzxjbE+hwAy3Fx5t6OQtbxfuCJi1y4t"
            + "RnKfIIL9LlbbS1XiHsV0u5v/+svIng3Whj/4P+t1InPFt/OCqxBs0hkKjmEqEPdOrUsv/tkLVcW7mdiKWbxRVchcsDt/+eeBrQDC"
            + "S6++Eo4jUPBxSX3qF519+aS+i139Yde6ZxouMxeA+ONf7gq5NIZXXnv1xLG0t37r6B/9ku/sYsPFVzfFrWtkcWI0jiFg+SzmuS4r"
            + "HB/0537ry0ePOwDs8nVvztWimMkAVWIVdXzYLW05JsbjAvCPLPzS31DXIsF//9dzZeRelllBLFX6R9NjhF7lV//2hgMT/Md/VGKe"
            + "IQ2Pk1iqdn7/pQ8WemyA+uzDnoI1V98j8qyWyseWzeml/z6MPD4AxyEAJAkyPpdCaVzbyLgCoJSKY5WkgCLI+iYWlhC33r89t5UA"
            + "eLyA2FUyXtbY7Gt10F69HfHEEJYCEg4p/ZO/uROtMouPrm3mBoAUWY5T5vvbfQOrAhfDqeDxrN0p3IXFwc7AiKpJmgWAlPvf/t6G"
            + "kL4CGfcWhuqMeCL18Ow7TYO3kiQql3FvYSQetxgtuAtIVB/3474V7EcDxWJiqcpRLu4uch9GHbR9SjFBsiqv6TW0ust9FLv2Ps5p"
            + "FJQxi1XR0y7B+yVK+nc4qylFhMXD+3sFqwGxL0W6t1Eliknp7bYjVpDcM8ioC6KYZNw5/zDjMmQ3kb2DWBSVVq6dubGwypRW2JVa"
            + "c+8ghQVYzDND1XrhoaOlHWr6qSem9ohJrFwWFqASVTvuC7/9y00NKvexP/wHLrhkFXYcOSVdXCxVzZ075GJn69zZOvZWrFEOipn2"
            + "kTmXAEitUTSrcqvm7ICIyB5RChtQKwKAkOQewVilWMxIYmUHxBjssVhLXcyYmz+5HOyy8eZb23sEBVgUmmRFSfC1P/tv1mOIjd75"
            + "S3/tYixSCWkpRYYWhVUDs/LezQgApHvpcg97K+PAqejigpzuHWQVwSYGu4oxsjcmfvOdw3UWFgTnzWYOsBIo3JXE3trko9sVosC0"
            + "1rlLPUXFcjeRPaJYKygwKY9Onm0aK7pHpSB7YoVQRQZQzmaCsKTywnyZezFeHM7W3WIDqkTFJAUA9fxLL81qfjzd/tbt0y4KWjqe"
            + "qwCC9WPHqgCfC8HaqK4KGnL65IJLgGruxedmiI9PExoXRY1qHp5xAUA1T52o7QUksSxsnLOfebxCAKDW2HNKQeM+/ktfqusdIPeu"
            + "sKVfr2gAEBTRSisAUI5mAbW7qs+3nWKKUN7PPHmzK8WTUAF0Th/fMiiglVvBIHEdKwUUUW6hF4EGRTSbB33Xrg6LHZKVEOrEi1NT"
            + "smpR5FqZayUAarMlTUGRa0Vzb8iKoKBQ8MbO0cSqglBY6HB644NdYVUEUeja6KN/rkWrqviV+bQg6FQwIf43Qg0sV9aOGilW2u3U"
            + "LFXSPXrxRMkyxcHZvaUShSoenkwEpao+vr4QFipIiIpyTbJg/Rs+i1YqWaKSilV9fLu3UmXzD3336VoLFerjW72iVNt4NhCWKsY2"
            + "oFyTLB5KPTjlk7WjR6uQYko5x3/BVw5oFlIUNk6fqBIsokBOnT/bIApqlhfmSiiqJdjshEWVSP/m4rigEkjv+o2BQIooSHLz/35t"
            + "1aConjcOM3g1y9ks0qtgZSEvjIBFB4haeFEIKTxAVQsvhrVKFR7Z+q2mvRDjxcF8Qxcc8fCnn3xvJpVZC5Lck2TjazePOCg6s+27"
            + "B7OcFZluDLgl7ZIfT4KloWbhwZjvXt3Myb0wd165YbjweHu+Rn48WLD4ALW1tl9gT233rXWL1rFa03c0BQB3EcLGdDSk+EDcv7WT"
            + "k3tBiY1g+8awax86rxXuTtilt/CoQxSfVm59eHcS3b0wUAKz9u7mhnnmKU+T3CGATa6/Rh+FqBWzo3sPjjQ+lmwv8qCnJAqNSXp9"
            + "A6fm+b4JbWLCoNQusRiB5je/8LUvn3JBdRcRK+b9b3lNAGIRB9/7fizesal2M9yOwmi9c6aEwpSDB/cavtJeRe0QmwwTkbDnErvb"
            + "5Tsi9B2trBErxjosTsDi8JVFv3r8ZxpKIOOtzo9XRZ9uEHcVsSLR7e3uwG+4nj+lUaxGnjsz94nfccARmO6ta//4HYVEexoQiHAC"
            + "oQYDYaSvgKrROPuZlhLIqLP6/28ZDHyWxwMQQIBwV5KqVNUAYG08DANAVBgIryWpdsDC4P/+/w95VlA4IPRPAACQfgGdASpcAYIC"
            + "PmEuk0akIqahJnObGNAMCU3eMAe+fHOUoTr6n3EkC+l/mfS94370Phnknmira82Lyz+N/7P+L/K/5f/9711/0z/eewh+xf7J9fjz"
            + "RfuD+3fub/9b9j/eV+3X5VfIv/If7P/8Paq9YH/D/9D2IP51/lP+16837v/CZ/W/+h+6XwJ/zf/Jf/32AP/f6gH/X4rv/F/iX72/"
            + "L79h+Unnz+T/Zv7nzeM6frH+T5ufzj85/2f8t6m+LvAX/ON8PAb9ev+z4nmud72fq//L6uf7j/z/Yz/e+Wh53/2/cF/l/+K/23+E"
            + "/dP/i/Sp/p//P0Cfm3+y/+H+s+An+U/2X/x/5D2svYr+6fsN/rl/8DG2sB/L3U3Z6RCEdloIin6Viz+xjzXWBQeGpMJTAoOvRzCY"
            + "Rf8s3qV8IY/4jyUhYHmX6EGK49AnapTxgeh2nOqbqgl7/R1NwNf+5JlQ+zR+gerLpb/M7lx1rj4JOH0Zug3ZrjdRInVQosMSnSFY"
            + "FB4akwlK7zOzA13wUToS9TYZEjx4DZx/8JzZad84X5ItoLrwctnyv/0H6soO2zxMpVDSO3IVgmdxEbepKwbCkswJp72wKwKDw1Jg"
            + "+jxiiDkpGoH2YbTPxmmY/IM06vNwCpRJLbskAFxJwDkraX62zVty2bVTu0EeVxT0Cn54w9GIBB/Zfa+c8dEQzNV0mGKaGL145+uy"
            + "Ta8HVBL37CYLLhNs3X1b8+hqJ79d4Olmev3Mv5aP1lvjQqYd88O236C9Ewl60NXPIsi1PzMSGBRglUxeRxfjDqVNhPRvWx/T/bbg"
            + "6oJe/NDOIzAqxqrNcTkdc3dX9EiVxT6PcYlp8mDA17D0N35BTaT0aNNN1fbIcuUvtUkpUMD2QFCr1ESKQ4/lXqWq/zxKUwKDw0uH"
            + "R6KMDuUI/pFC/36DyEGa6CEEjarfFBKkV2rq3pQRn+flB2VagkQ8OQ6UmW6XgIYtTajVHW/oFvRkRHnTECg8NSXG7HmZ9dj8veVN"
            + "WKtch71dr7mMyi2EyD0LENT+kaaAyyRAbBqjljDqgPjQoYaelcqA+roUZzoKDw1JbRdFxelyU5RmAGcDxuermFn8qu+XxWslIhkS"
            + "w8prV2VhGBdLsAEBHevzjZMTq0x9V72pbPVaY+mHI3/CeJRJAWpGWq46AFveDUvKS6VgUHhRyB+oQ9RPnDrJGntfOmZ7+TYiQQ3w"
            + "tgaYI0+bIjpyH275bVgFruHq4h6N3UvoAiEh1Jk6y52aKB81/v6RZp8pW0sOXl36eMdiBdKW3eBQgYyzC90FvjwphEzYmoBKfh0K"
            + "bdxf9kdIJSqpG6IvoFiL2i77lD/AB1bWz46mhvlIeuCKmx4E6u79iDd8xbMLNV35kU8EvZLM+uyqAXau9XR6G8MnWso0enJ/3j5S"
            + "AWI5MMr1lpURFKsgnCDc45MiJ6JSPv9B6Dbe5EPZventAL7HtAA8TGZkFq6p/dpt/4HTIry+WQEppwk8LaIcvB/v6Si22OtjrQUZ"
            + "9LAbdwFKiezEIT0/PkahI63pZ8Txh1ojkBGd6ymkdPQJpGhUdX6HXMUeUNmmOF0Bcx6sE/VO+mdivdWxlV8XiSozNLIruMIB1BS9"
            + "Hf2UigyUPq1mkk+V+ARDjJiqO4qDGOUANhcJfuI4zCMuCR1jbYIPWxT5OoTyFwGIsM9BhhvWUH2uQOlwj9Km1ZSciImk3wY2K0Ak"
            + "rHnDkn9Ggu2XaGRXyXNzgbkzpZWjrbTcm9wzNRXx/arlHv9/4E9+7zuGymjWh8km+oHNdwQZgEimGJ3Lh13wg5Jn7cnvk4dxuzy+"
            + "Ozyw7Lb8qpsaJDb3vtu2sffyV9wDMTdGFrG07OyaD/h7CoHo7ygL3/Hib4ts3eSpEbrepcGgrowv9A+ZB2jCCsFrORHF6QeLWCjq"
            + "LR4h1fT2p35M42cGrVlisHCYUTCv5wadTVSwpbkCpWYx9s5ni72jTtUzwfnWcrr844bomOaJvDd9ix9iXYgB+UWKUQ2AATgbYISo"
            + "5V2Mxsr2n1tlzX+SuCu+PRdv7y6b+jHYl/d/y52nym9Rm1lXvJ2qSBAV1HMvCEsYmxwewJOEBAtDV2YNCIqAOAMkVsiOzsx04DfT"
            + "UVGRUP6SG3ZJUwwpKAU/8yJFN+MKkZ1P8QmqMMOOov1fvF8pnHv584a4ofefxWf6NlA/o2+5+kh/gA3MDUOg3+/4tT7CO+PZLyG8"
            + "D++eBLEPiv/UD+Wt9VsvCJLDGl9XrohuxEaqjsc7gqdVwaBucaseJsZd0WwpWnhxTGy1/7/gh/82yrcu+4LMU0byg+64Af4wVLUP"
            + "TpEX9hJZXMHSkru0r7hW/Fexw2ry7DMQvz6F6pSUf4ne5f1H1HgKqyTyGdTHG8MdO+00rElU5wlU9bwt/blLWP7TUijOjGzwctxK"
            + "QYxRRTjOOw/kFDgFpOIDHZ2f4HMZHLV7LH1xGrnaQHzNkLK6nJa5Y5yJDk1D60dQyExvyhUpG294+1Ez7Ccp/y1Y99wsXcXVjeMs"
            + "c9Ptw4lU2uSMTi6MO5No0s7+G3QbmLYZpnvVWdlv3AvCk+9VDPESO8HYLSQk3mzZdQ6gSN8H/Govk3LgaBFuIn2kYradDOk725MR"
            + "CKQI7tVAsO7hQ5oDvagAMIBLEvF71ceOdbqGk8m0vyGZ5ySQOBAAgfW9YS9JT0UH5ODAOse7FUhqJ+X/wNFu04CtuJuLIVGVitkR"
            + "w0hSqVO3gapsVmQiMzB1IqTw2O3boTNNHSuD8QqfZcYAH8HzjHoSn7pnKmmyatBfRwKjQWkyfuR8bh0+Hy4Ahj6SxKLeLq0Vqxkg"
            + "0OeladnDXry17GnFkZX7hvFkM+N5wgSbiLr2gV481EzCM3p3s5ZfgT3PuIPRQbi2ZbNug/XSvz6N+rNzDsPHadFMM5P0nAQe5etE"
            + "Q5VLnqXQYM6HZLHliJHgqbfzsVxoIoIHK9x+3s1KwhjkC/DYdS4UzSTZwCeyGxW8xl4eB5/rZMFC9tSxS5Cj+y1hyiIHl0LZB0yX"
            + "6bkFam9tLv7pYYNGFjJcB7ki1o9INF9i6FQxF6TtucXMs05qJumcnIk6BSKF/rrCLxqcwux8X/52mlmpMdmKJji7667p0hA4O/UL"
            + "w5qokYEpNaEfpcVWjXbfB7C2RWDHTau2T+2yZ0SLQ64P9qUMMg9Z1e9UxsAayVBZPektlyKDOed98gGCLO8C6OwnuCX6FT/BvHvT"
            + "JqHRUFShzKkS3l7ejgdon8PWaFHuTfPKlGZAggNQ4GxbV2kET491Hy9dmuGq6Xc2+Z/eN8NTIdaQ5wkpkAWWMxfw58B82Pha79T3"
            + "3/8M/mVuPyoDYi2INLyjw5GywBI1lrBcHVfS/iEv1w7sNfqdwcsNUqP02czjpk56E9BE+1Gt6sKileRrs8aGoU0e5yHWWW1QHywp"
            + "kL5MIgbK1AQUS1EZr0WvqvoXmRLQSH0NVOcSTyoJMjt28N9Z9vaKU4E5w9lVrXqVjEkLzYcLTjgt1lQIJDRKGj3tycb5+pJYrARq"
            + "TwYs/DdyJdkQ6uBlO4ieI93nMyg0jC7xvOwRTesCUAjsXTwyT/Yi2lp39m4PkMx8VesPZh6bDxssrKTF/NSFrFqviOJ5bwI2VpuV"
            + "9rYekecYfLNQXGBdwWOwVTLpIvrRvLXGf/FptWWNPcvB1QQu7PcbwY4xvWmZKR+pWsdDHM0loEzYi3mVNJLoaztPHG5DFIAexxNs"
            + "a21e2v6YqCh0+iWRJMuETdUEvZhpLeWknu3youXhs8uMvHC4n8ARbjh/OmjK2dYA9qRF7DVBL3+jowztHGjyR7kbSnbL8M9oCILa"
            + "v1eZb91EDJGmOW1kNqTCUwKDw1Jg5AFKi5IfjgGnItcufTr4//EsSLzUO5VSUbuZMhaYSmBQeGpMJSzJWvXsO/JNxcm0jReQP0zw"
            + "dobJrZEhpZnU3VBL3+jqbp1PGHWw5S09+pGN6baLQngnXxjyequU9daww3YIvwS9/o6m6oJe/QNmBpLL1NTLrB4txquTwB3ZbTrh"
            + "W8HO8ydzbYGlq9nL9L3+jqbqgl7/OnUwTv+zqozcZ+Oru63Z7vMl0dUEvf6OpuqCXv9ji+Xg6oJe/MAA/vtNgHvBxdamR1B3lnVn"
            + "2Jp1zdGbL6f/Nz8lpvw+I5qZN37f8q/r2r03DN9mGzVVrCASqfpui1/j/4Q9QhM10/ULq3iqzSa0U2hFXPcssCVF1iydnL9/Co/k"
            + "LwNf/yb+hkObqITIJxce//eITjU3PFtvSonfvrGyURpbKTWZXKx+Un2nAMMGRTX5mmDwBVJxZz8y+uVIIylPG+sREEfDBLFC/1JA"
            + "ABXbt6NCUt64miw2UzRZ9FwdUlajG/P3jWtSNr2pSrVQZv7XmC618V0Z1jJQWOjg7ltQITAo6hQxVPLyF4jZ/v/wmqMaNOEBMD7O"
            + "eui00dFUeUOctE+RSRjVAPBE3F5QU2JpYMeDPduUizyHaZa4oHYEY4ZxBhmJq0RuK3koWfakXpM4gnuSqDo+7JDJHIF3ZLWSfp9B"
            + "nlGJ5WA2mS3UWqemIkLD12qrkcMpynzs5Dry4y20YpZFKrE5br87/okAZZf+B4G5RI3tZHVIWN3xbxEEdXOdfmTeowVapHHaNXjO"
            + "y1Aucm40PkT18LrHdQkkd5NDiHucGA2caPa9Rdu2GauEO53onAoAch3hFeZwzfmcYF7f7TsDXATytIlstGePBzzzZ4uZWsTG4RE/"
            + "0NGRzURQ/47WuWU4VKOGiX0A9F7s3VRYpHU/SdAWcz6rQW4ADz8NBud7t7mFF0/gIcYyZjmoYpBWLcjY91fDhiAnMhe3jurOJ0yO"
            + "13doPaeSgYPCCCdP8RlsmR9RkzI2ySoiOVso4TRybwMUxzoQKSmJwhMsfnQqxMM9YhNwSXjk26RWBuIeUr81MrrpiCFx4lynDrEh"
            + "jwXfKHNLAaaglqzbzS7eG+60EV7OHIs/osgb1ryf/FdH9L7gkeuRwXLgWKYlKrq3UBYsDmcH4JwRRKCb0fR6/T7wQ31VBzWtGGqx"
            + "UxNauJzERfbXVanYSqwpMozWh8LYSofk2dcY4A8e4s4d8Kep2Tdy6/Cfs001tD47vLpsz1BfSzFRsfvQj6z6HGOkipAqLfhbnZFW"
            + "nuMmt0/tewYQXFFrKFKw7eDcVH/EJwnd6l38RAlepaMdLRm29+nmWneOwQTk6EIGlAsdhcG0S3N2HPvGVWt5yejtiZriaPTHfuL+"
            + "rrehuP+5aGSAcSmFKl2ezYE5p6cefJdksOB1xZ5o3QrEQO91hcB8cMq8LHMkyTEW+rs9a98DYdY5vNw6bUVgPQwbjaR57ou+zoLB"
            + "a/ljAJmyM+ZTLlKGzWXLd0EpEKJLKUH19xSe6GArcrIgb+NqhvSf8OIw0iKM90MZKi9prrEsHTagvQMN4qe0onQgp/W4r+VyX9O0"
            + "06ahkEvs9ZgJ7tZvpgNpLwZEkBJNHefv/ylgX4NrRCFb2mbtP1UF//WZICTJjScSeCh/zSq4y6vdI6AHby7cfLAe+bm05h2Bk6xY"
            + "QuK8/AJsm9xcawoo6Cz6BIZk+5WsraZ1iDBAHg+ybaQ+vBwAfifLfwebHLAcbekGkPH3//H4sJtQQnknqq0mocjngt8/G+oGqSiW"
            + "jByouWTT/9m/IKj2SoT2/l/cSZVN9aci/a7x+qNnw4oovOxpW4Mc1r/LGzssdR21hmIZOzl5s3nJ++VI02AN38Tgjt6wNjZfJWd+"
            + "pjGJ8LBfH7iRvWo1ySfVhtKiStXa2JUKdtWp+YQsomLfEY9LJyMcECStMszX6u7Bs7XxmqbWyoubzud4Ah9yD4gwEBKos2kX/UYK"
            + "8wVSJqnr3NYj9h8+JQKqDcdFSdSTEr+xiK9Q3KG5vxQFOCv8S8f06DxB3TT/YuDv1DKclMwSXX/Zs+ee6UrEYAVcDgBAgZr7xAJp"
            + "pBnRvq8FHPemdi55eiBZwLw3b3WkLts04LrR0V12itX9LhUuzgvdYXUUQgYEO0sJpQAiXphMror6PQ+cM3w3bDWx8zsmRpuJVSnJ"
            + "NFhCq20mJo8Gz8lFGKhwOq9P1VT00i0enw7PHmD3o46Peg/WKgu3LQSEUKE/5mSMyLnCLsyvQsDKJ3lRxsRKSnf5E+2uZXrsbowb"
            + "sIPx/tI2WMXO+COXClaQcIVipT0ATtfwr4L9eUcTd5T37YmZGSEDan+i6Ba6Jr9YGAE+g5hsWrTb66DeQNmqAudXWyL92s+mclpM"
            + "ClNOc19WhjWzvHiZLCLT1XtzCP5nomgEFbvjFS2kwPSQzcfkYco1ycwnxMLBjKLmUVzv6xCX5z+5dPc4Bo/GyoEa4lDIEGtXiZYZ"
            + "4G2PAS704GNoMnh2GyIOKGxtVDx9/S9Px5ujKs+tjyoKootwaxYKUT52KQKcgLO4luKzMAvf/au9mwlwKX1owBnhQJ74HrxfzLYY"
            + "jAEUC7vK3j/jPwJQLm2Zodo0zVj+YfYlVf8L4TZviURaSYOsdcCYNrvpSshMuIC+6hH4ztGr3S6JXFshvwZmYNkq178CbGHFDQW0"
            + "9ed6+UJiKnTiCRx6XWPTQ+9MiZNt69mUAFhcnedDTNHSyPQvu6rbMUH8u5YIfcYxTc4H2GAAFD3bnUvKcXW6atRsBLi3+pz+4EaZ"
            + "fM0uYLtB20kbv7HvFoAetD8YFl1dFmvwGpT2ovOGaGpbVALR46RvDnPEcIggf09fs15qpMGfDGeysZdFIJoxH7UHxIf7iOzkVGJA"
            + "5in2B0508VzSWlhY22l4RpuRIo8t49ovsn/CIWtvhApmMMwqLpb+inZCC/Oafc7TRQcn9riRHi7J0uN+LDERlpBTfHf2vNPpn9y6"
            + "swvxuafJwHZNZKoSKFKqVkCWhIHpHBTi2Tt37wpub1GT+QU0EJDUFmL6gkgnoFtEtpcd/KSa6mP9PHTV0fgPdCN17Jp+IGy4qrXQ"
            + "FyL/Qwp3C0U3lU5+5nI0+DjOoih5o1PBwQm1A7lxz0AUkL1OfJMh478qVN77yyOpy/m62Ayp6mMEpcxlD6g6EhGSoEzJsyN/b3yJ"
            + "cKKoKoBbJt3yd0xfFM0L+InQX6r3xcRy+KeGmUqGmqZ2LUno6VnIxxPj8FSwxMLmorkOpMqEEHTuK0i/4K13DY3evzZ51pJVQ8ck"
            + "FeobTuukfXJWUBkFqQ/jd6A5yGIcMnTVXTU68s3pi0PFhWfYLGDrUNRfr/OFLyCKzJfulbJ3XmPWZNH+410CY+vgTEvXyKFEBRxY"
            + "AKjx9FrgjIfoOgoi7PahsQWNZ5ER/MtbXyHbXhrBjjOFI9lcI3qzhiWLyIDUro0rBB7fs8LipSRBXhDljk+NMJv19Vnhw/9NFi2g"
            + "lvR3V85jL2X6FFU7AlWQAV4fJmRdd67DoxzN0SuQ0AJkmoN/hJ4R79UXmbZKklAgvBC9urJSdnA8u9jACuPfOVSDDH60K4I754qg"
            + "UJ6V1X//FT5RUKIBcb20mJ/HBMFEWgHmwgOxIA/Jyu4Vw1BbqngKzXxElxl/UKrr6dwZr2D1vv3Zj71PZZ4QBHFXqR3oT9HImNCJ"
            + "F01QkaPdQAKbo3xaa25OXDuQyjGL5Znj4TuG7fH4957Ll5Mfs0r0+xhtJAczfMwbjWvL6hXpEDqlavNE6p0cCPixoUgfWki4r5OE"
            + "i49ICI/ecpH/yljtXvACKfazyJQN51Cea9YahE7FjjWAjuzSsn5LcGpHvS9RV8KPRHKUxL6Ij4BnkW2Lhe2qwt4B+z8C2U80OLf9"
            + "f0az4snQ7g+HJELy+KPcUrqYRIxSUZ9g95u7pK0E37KKv07Sse5mgXRfZi7ahYl9wG1E5/MZ7eYq1U6UKzIVQaFccfe6Wf4UxxSo"
            + "TLsHt06iBC/iNEY/tpTYtuu2uo4xQ3y7BncwuVbeVOs1+JOKUUABSDb5Y5y3y02Q/jcIjn0fQgnRGTdDQNaoZrwd6+ViLuCSkzFd"
            + "t1NgA1MxoVzvsXWE5Wx/NjTdPrYwwy8DnU172cu+Vl/zdxHJ4Jr64saOiik8RLWDNDYdqcIWmkG4/9OPyqoTXrYOVOfGWmNhse82"
            + "rv00aW6OwAHoiKSR9joXGPQOcK7SoO/ohXg0OvqcwcEfz9jwn4gQsC6J30t5wf/2efKVwwZgsSXTU8SxGBF9BQWbgH4b9C9khT61"
            + "YIx3qxM1upyfJo4D459gmUMcnN6c2v29ySRoLVLEvoriteZLTLQbDW9dD/oarOpRmHI5DcscWZ2x6nMMch/7qZQ9SF7CiMYQAjs8"
            + "mwDMHldxj3Mv6y7CdzicSYH4QjmRb57w0LOhRcIAnOWEDYNdm2/grK1/gTyB/DDs63NtchqRn7eUlZvvoMtcK4dFA+o647FmppDk"
            + "1rZMIdubyhm0nTLKgHTgyNW+mN/6dd4N6L509LIlWn8k56JQRheC93znl8EMRdCCVJYwIJsAydf1LGCyJZQDEg9AztQDDpj0NrZN"
            + "6ToJiW8lFKroFqB6Hku7hqbLDixKjNEO/5QM/m1S1Ht+XRYcjHrqkvpSzemEgiZbRjPCebV1o1yTuysNPzx1chV9SbdB5xvvMPaN"
            + "jMhGEmwbDf/YAR7LWLX+T7W39cgAAf26p7XoHzc/PcLuDoCCfQ8X3FhLb158yS8e6M3NLkOR2j6alIeIKwM3C5YvoUhXcAQIvPm2"
            + "t9Tqww3F1LmPa4cqZt3edtZ7J4j86r0T/ot/EJUQdGppRCuqGWzreF/+AdYs1nkvCuiQfB0JT6goPFkUKGp96vNR3P7zZVVZ8u3+"
            + "R0bkNva3vVExZW2GJWv/Zl/CoRL49/rCbZQJFfhn8a3Xbjti2pxmCKCET2VZWZqPhO5xzOeymBPqmBtP6a02DnQpcmN2JnvC4QUS"
            + "nFx9WL8z4YcdwW49w6jDyL9iU3OqGIKNB1prwR5GPaFP+8V8I2La1InknZWjOFpd/gP01dlPzFN65XnEjghsUo8efFJKa+/2Afmd"
            + "4nOdlBXOLW/dLXELuYvefNmTY+BCj6terdh6N9SclupmiN2GEMPTGeoGqgoawI10NR/PtLRGAZOjuNbhneTdY15PoTOijEoLwPls"
            + "46uzB08xjr6tUv5BaUQCt/E+0UZtW6juHkKft748jPLYyTVMymdWGeFcLxoZj4ivmRPGvdb24MY+Q3zQq8SJwwUU2uRgyzkV7e/6"
            + "3y99bu1Cv9vF+ZLGEEhdT+ENRuOiAbtyAW3khKcLagQ9N6mSa8WBF+WPn7+iIvCgvnhE8Az6KVRvA0N7arDRs2EOydpGEdYd4Amc"
            + "hvJYZzr0K9jOJKGxENYvpmBHjtfdbKw/1v9kgPo0elUC+3wRJeSil/bo3bqbIbKViK+txhCPJy2nPZRIK81kiYs4DNY2gCOfFOsz"
            + "Lr5C/AtcgH7HJH47L4vMZsqrqHI6LzBzU6mEzLEqqAfaz9BA9Yfy8P/xKb5q8woyhk6nFRbmmJ2mzPLyqr3IxeSAD6fUcu0+f8ux"
            + "v2DXaBpyOr/FrG1u6Nm8dgCuhXe3AekciKGs6Jc+znCzt1156/+q16Cg3pJE1UTOcfi+hfjKYRadGWj3d9g+3uxumBcg9+7yaQhD"
            + "rKqUfTNsA480l2fnY2EkmHA5RyKv+FIEbBaPxwnJd1pHA7mkv20rE7HZg6EWstmt0+K0ZJXHPVURkhO2N8sUf+Ph8c29TvOU4Jn/"
            + "l06N2PNwiq9XTbq8RukAA0b7b+y7amWQ/nWooLgekG2S6+qE6C5ZZ2w5TAP5uAM/okReRjFZewa7rjPwQgtni1OpBuVB/xBb+YrV"
            + "zcHdNztshFuyFUbhRRYNJJ578yr9N0z2bPp9JlAHNy1Qb/LkG6Yw83yKJ/zRAsAE0Sk6Btpqzu9llqwjNag9a7hFq5bBNYBpUSPO"
            + "qtjwZG6dFGFX8th03BhtBAphiEaZmDV/B9jyaaEpDOQ95ldYef5pC8/iBWpZq4S9YvalOdxTPckXZANRCDaxZ+itqH5xnmINIsfr"
            + "cqvMnWgwvw/wDt6H5p2v5hkKxHQmEclMrH9Les7AKT1sdK25ulGeB2bpikhwn68Axhc9cTXMkjzkDRxYkX4sngPcql12/jREmX2U"
            + "1AcNaYFUouTNCp4JK9cfKcFNy2I5loyboTMCcdQ+t60dy6n1C40xREAvcO2tpBOc6hB++l0/BothqY160iD+LsRH7xDUNXd7Iy2l"
            + "JXPh5jNYWoL1EC6FBtFhPv81B8XLZEluc20QSDVJX40OOzTO71ldhmSWmd2UYRdJr88DXqXEY9pz76k1IR50vqKPs3O+ms2fddJ6"
            + "ZBt9JB5ioewPm+tkKRkGRQsFJkI1w8pr5lriPuD03cG5cnGY2EU1MwMlZT4CTRLDpyq0p1BTZGKHQgU0f5L+ySDwpBKlGR4KgDnu"
            + "ft26wSbJt2+jaRGUzUBQqhiIYxKHaj+n+VI0fNHqnit2/8Mt8OC0aTnBoVrm0iQCidiYl2oBiKssKkYRYiuz+REqe5DAmHAy+BdL"
            + "moAwAU+qheWAlTzLrqDBuBh2Uv9BC7NwWgYFwCJnt84wiCbgm26qONJ+mzqNiCCaHyu2VG7NEfsLi4rVKFOI+DY0NprdhzOlB/jL"
            + "Y5HPtNDuQEjGQ0APBjgLCxfvYpTYt8If59jqI/T5TaebtyDcXN4zpSTlc5z/ted92bjAeiBkiqgky+mtFMX1BWuWcsZFHA7DGYiJ"
            + "12OAJqlGzXc3gwCe15SInyKoMLLwQs+A+7N+WmQFP097JQgSIA+xl2hqrnAiVqL1/2ZpFlTnR8TMyl+L+BVKG822Fq/66bPVlGGH"
            + "vg/S2WusjsIY655/jO0d4iFDa9O5Ex1mY6FCEQpeWdRFl5U0WTYDuzHoyGv7xba+MKRJRZiD+YQXGVB6fVpFyk81ju2nf+rJoJax"
            + "nmFXJYM4Xxpt2KU362R/o3IOj6KEDok8LDEFGt9uV/YVzil2yoZYn3Qc3rjhrNFa4VF/br1BFVC4bmVtPySaR8/zYdnWEFilwEK9"
            + "VBCcohisMCDgY4zC9ZyAphgZVW/DZia16QQapE+b8XHCE2Ce6iZbIp7F57NvKpQtayxHEQMlUx5p+wVTi+zo6n4v1T5Jwdo+1anx"
            + "1B29VtvvT2aKEJStW0K2075Ap3SXPXNQz167NOCfz+a0NBo+K4Gu6xpZlglEywgpleeqtMuR6GTr+NZ+jhmCF14VAHChWyp57CYW"
            + "/90JU2abCayJ6dFiyUyj2uUEVU9vgWi+sPaS7WqtfjVuTZULJqTAmQMZwfKWYoxp3JX94BEB9b9XXRY7p6Nxfm8k4Ul5lTxs0F+B"
            + "9Tz4ICZvITXSRd+91/MvU611+LYl6qjp1yRHaRAeYP1l6qCD5QQXDAzMv+E16X+pkNDYYFRRffqJVNb4GEexZy/qv+Rm+310PfkD"
            + "rsaUmquO5Iha1gNbvhS041gabAqiuXAeYPuWQbycFQWzrbNGnsejKXmdZURSw5ShugCnUdfOcyvIImAYvsrbdlmua373sLoDQ07G"
            + "GArifyRVtmIt6T9MwGWow/TGsl2zlWnN7WM4LJemNViFD2LaYeVkmx16xVW+X390ubW8fO+6Nf8xvGz9/g/8nVRHCtN9ycgwPO8J"
            + "Dt6p0BRY+8DXdLvau/s0v1SCrUsZfl7FDTZnfbzFtVc22CfTV++3JlqzmsXB10Bl6MbeRtHPa2Gipl7sCveSOIZG3YHTff5wv9Yu"
            + "38fWsOV2n/si26NQRYwycf9dReOuxC4GTlWl4NOxUPWidtdCCEn+teQhtIqp9OmoD73IuTq1TcwMgH83WOI6vbW7BV4sSBHZgyrU"
            + "F3GRWfOOa2P3dS8mc5Co3g5q0ZAYRDsdWvAF1XgxTDijkbEkHTU9kaYVmEoYclrS6OG68p5uZDj4l4ESspsrkeuZKtNYrPrOtGHk"
            + "Pnsz5AHCwU0RbFzeW/M1n/pQJsTp4p5X4F0t+y/OJh8R8bAsSW3bn3OgbDJ9Nlf/mUto4tf4dBdZenmhh3gxr44VzZ+Mexu0fuu3"
            + "knAMHZSa+RZJphz2PwoSSvGMxWDbw8Rxj+VYCHFkAe5qlk5GjIRplMoJwQ/q9CvsyiRoGu+8qysoSKN47LKu9PSMyIligKFL9g6m"
            + "nzpzgjpUvAoRcd7F+G/QgMKJD5x5H3liZyHp6ti7TJD++tBu0VfdkXYarVzrEFe5YFtxsFhhls4do2xGvOWKSssTfFjsG3AmzYEF"
            + "vHujZxYm0ZHgr7JPYvRU8AW2cGVUBaojPdJZQNoGUPiM0a5EB7KkwCL2r3dBP8uWWn/sEmeu+S98OgNk3vjWC2HqRvBfpqX3wG4O"
            + "wuIbMOTORdPVThVHbd3MJtwEovMi28HJwMWvsw/cdAvfY4IL2FjVQiYuuD3JLZF9hQO1uKKYOOVqLsU7B+pWAd52ImFEpJms9SPc"
            + "eNSs62eT0wX0yuBIQzI1cMZ5q8ww8t28WHijsHM9D7WYLuJc5qkF6/Qiy0FJr53LjR45Q/wpszQM/ELQFaRTnAwiMHBglbNJliQb"
            + "luO6xwKUGSrGy2b6CxoE6EOlrTpg6bCLMnM2ljE547iFB5LgAnEulY4Tn1IaMJVG0DW6Dg5HvX826A5qSrVwMbErn9ci4fO2/ED9"
            + "F9hyf15Ugz1aq4F2m9f7PkghQmZH9745UiK3RGjJrRLZlKtD0WtPtD6q/wWgk1Iro9Mn2wtIVcgtbcEMTATEwqqpDaaLvt/kHiTK"
            + "WS+eKZIK7TzYlKcSyZr2HTu5wolr8gUYXLR5upX1Wgyn+KL4tY/JQMKsLtB+ovEfr0EiIJK9FQfniKYUUyFaNWCveI70JuPJJM5p"
            + "GGczVvuYjVJsGgv6r1w/t5kinvKl7+wppYNzztwnVFRs5xJHhs2QYEmQHwfXoH62is9UPZ7UcxcdoVdRkUqktVclt1ZaU+nnAoPP"
            + "MQziZSGAYL0aKN+EunqYeIvFJ7gHLXxoT2U7C0hswdQvhCpfWCkBGVk1k7swudjzJSevRl+GYNClK+3xaibRhiz8rh+kbyZ0wIrC"
            + "ENp1LlHhivXKSxUsT4RwlfldJ+aUsxM7qyb/m2KnP/lMe+DdeDi0fT/3YNl8xaSLsC5ADhwaRxRED1A2VOSn+KVezmx1Z2pD5zU6"
            + "M0ryquuixbLvFoQOe7n9akL/U5cTwjU8x7fWO7s6d9DqLjaGEaY76HjAyz8ZGB/VYfoMUBraYTErSvPMw64BjDXfjCiq/ScZbqtF"
            + "kT0vCI9NGuMe8s4ySB5KTwXZ+6HQnNk5+SUBqiFHYOB4nPVDIJG/r/2Y0lgD9/ypF8mdMrAKVtDeGgmz4mHlS5DFwiFa4Gh0hb4c"
            + "ImDlO4G2/ANq76U9RhRxWmfeT+uUDw1EOoz1bH40uKz0AlJKUDPYuL2QIspMueCMf7y/rxuhVCTwk6DlO/Kpr6PfphyIS8CUjHeE"
            + "Y9/yQADtoQinCtorf683qhF6f+nl3T+nnMkGUJCDzZbRHWXbezT7j1GKY5rR0m/9qj99mAXfNOiX8KexR7g6rHF76DFXZyR3sWxa"
            + "eRBu4UwCcwRcv35Yo2jH4U+qMtCcHxa8/WLbnoJVMNaTsOP0eYvJQFsIOdmmMIPt8fhTchg33Z8MEohl7XdkwRrpKbDX9GkexoVs"
            + "Z586Ejw5f83b83UgPvarIM1MFS/y+pIkiLWNfI6qswIGxg7XzTYBE/vG8mquwk7yV80JMpPxuqQQEcbkYvX3csUOaxLy4ro+YBkG"
            + "PdkrpKALfgbpGbXmm0unfaLKSZfghkV8MmLUU6Mzqf9z38ofnc2vL725uu3b+XZB+4RRAw8Kw3LBBh/l9JmPLAHkLAILSK0cwsIt"
            + "NmHiU3Hg5M9ISqWmPfoESwdPCPlt+UeNUb2sO0lEcC1GW6lWFqktfOJK5Xu7jcrBgHWBcgDa6ieFfbP6hs1E0dWlVAIu2aH9mw1s"
            + "9c19tELIFMiwSMcLpuJhOw0j7WAILnWqMiUuzTrwBFP3aUN7Vjv5pt9Un3/rqQV2rcxU+7R+poBhhr36MD8sTz3A9/mmdr1ih7fe"
            + "K0hibkVMN1xTk+k0yi/os0+Gfg3SFUNPBRzN1LdkAuWgPQd84dOz7H7u1YD5GcuqcwYWNdE7avEvT6AHBMmVcXKhP08j70qI3xOZ"
            + "0n12hDupDGsVmutc5afxEj2ELNf4VPoUhfji8PgJyflf6ARJX1cFsT1/pwNCZuhIZeJxmH6mgqai+PbSeb8fmtXz+m2ve9McQebq"
            + "V83ygpQH9aLY6/Mp/HeKRX91/wSD+8BG/NMFZwlnU76Yx2ktKmEIyCwCFTwNgkGrQfVHYV+SeycnGI7G/1/o+cElvK6qaTqSUo8X"
            + "DsopNv5x7QGL8Iy+PuKC34p7K5y2US3Hq1cSlYFSc3aSjq7XbnmqUmqduG5B38rJpgc0TZRbAPzirtzmZk6tygX64umJZngVaKGt"
            + "+62KlLnPwR3fl7lpY4OGPSCN1mbdrvovWI91gZbUB2QFOoJ/5YbrCrrBy1+2jSYdb1Cvuwv/ybiirAWE9odoc9r5GNeKfuOza0sG"
            + "wnX+o/rz2eWlYwmf4ZqYkCwXnwxUrc/OdoM+mwgJCxh5r2NeW7qntQK3hHD/B+DdbUswoQ0yH4My5K0cyPA+M0eb+V98t7RLU0RV"
            + "tSWqC/BEDGu03BnVyfpWWF575RMX9U9Yy5Te6Ua6HHUtr6iAAtZHS8OfCxfFEP9mUyp0dVj+CXX9NmFwquxClYRC3dv8M18uDNOg"
            + "JTyUZMxISGqnMFi7OvQ45uB3t8lFOx+8qa0pbQGU3NI2fv7KHwCkyRJlzwA8n0jAW+u2WGPWI/uSEioLsjQgJq0r6Qe5JUnQB8na"
            + "ZAUaid5iAx6Ioq70DW4i5f43KfI9kVrR7/p/GGuFStnatU+Ls/lCy+0OkNxufl84UsSMG0OBBnZtFqA21pFloj/HeOrlr/YWXiWP"
            + "LGPITSefiwLTn9p9TTnlPpYNnCqcxpX1u8r4zev9pgM/JRJlMunzsP+OuSvlldeEgMNeyIH3fc6rOXwuCi0j7fXETCL+t8y7yluW"
            + "97DH38NfSJ65HWvk9m6gGcvD6Te9j+xLizDGF3dJtaseEqjhKZwiSC396OuoBfCFxjM+mGETQUigTZepyJeoED9IbWHgSqp8eYLh"
            + "j7qwANkCfFZd8Y3kM+xoAObkUlavcGkT5nvgCk+oCu1cM+aBjtkeWB0jRni5O72yOFw/11IimVcI8qyLFK7W8N8tldxRAt7E1aNw"
            + "eXchqveCXE+P+OpXsDt5T9Vj/5cVtmcC6QfHRVHrvHhDTeW/cnRNrf5dFzb98/nC6bDxkRZoYY4Kr+A71rUHqhwnkpxTv4fo6riP"
            + "DQ1CRYv5pKYzExl6ehvabmItE4KmuK+qIYQ044SGbiB7+zYURJ2ljNetWuXdJGrTyNinAcVjILJVsyrDUlEtyejbA5YVxBqpPkp8"
            + "M6q5dR7t/1BMDIrecltAZTq1nFh/1JXAtrulntEY9fa43FPOmpjZw6WICGN+Yskpmd8Z+tFMS5c82PiZctlXX4e5lv9TRBNOCDEc"
            + "gakrZYwqKy5YWykQiWrP8DnyW0s4cy5G1MlevtRp0Mx7RJbNiqYr7GPjC9YJjL8gLkhDLOLCBvDQgM4ClsgdPhJYyDoNq//o7T5z"
            + "OynvPnSjHtWSDPjK3+Z0nU0erqHi1W4xgnOi9233BrjqxmDngGT2ebv0xcFMsTsJ9D2Dfa6PG3QvVrMO0hLcxAzpzU5DJy4lRBuv"
            + "AmirmMmC93Pedaep4Hr+HsPmMj8yhm1pSjmfMEXaoXZdbR4a6d8X+xiJ/HAwrCklbgOfhU7r6mbOcLGc+uq+GRSzrKmGDq8CbRnw"
            + "2956yTBTCD2V7ueJgqCgqaM9SA/U3XaroQtJWOQg2Fmjk3TG93Kf1Dn/1/NJGmJrMVFFqJCIw+P89FwV9ZqBJnOn9Aqs+p7Ew0Rh"
            + "g/MN353BGZkr2Nj3doGePfZZixLWDZxFoOgRXmKUvQlPp+wapMgUMBXXH79mQax23ridxiRM8zsnWoUoYkRf1dL40m7rGK2WV1Db"
            + "y6L3EG3ohXOwmCXzVXOCDRKy1/Brd7NSfbGPpyxb8/vXKXBh3ulJvo0b5zJeV53C1nS0/FMd0Rmk+WSuVGDaoiZ8iax1NjZjdZH+"
            + "pgYF+KNYBTq3DabwJGG4tMUHXTRabVXsraDMbnB6u9NohzU70mi8mTNe/m8kGjpfKi7NPwU1U3tHjKAAIdcSNCbtMIeffvqvrmR6"
            + "e89gp1/ChxzzyE7zfmVIEYkrDS+kFk/UtAeGfVe/K+xNJGlTE8VzfSpgwSbyXKzaFE+FQ/lfaS+y2/jq3b4WqhH/BX4rH4Ry5yPx"
            + "dbYT4U7qa1BaqSeZ7Z6+Er5HDz0oLublLpyXp3rXvceJrPPihp4fTTXUfgWqM7LsFfspsrSjt0fEa6ukMTKa508tDy/X3JOkV2VC"
            + "iWdBSlANOtcVTnlK50oM+kZSMbmk3wxDkU/uK7xVuX/LXhvGiLV8DnrtlCQ9xKxyeNh41Sq+2D1J4n6rGv2OYaythUrZydoi9xtV"
            + "2u/fn+be++tHPOoVh6+PdD0LI5+1JMu7j4vYY9TFIFqPDYreJFem+mY8BPL8fmaPxtVRQFLEMMgqhzI+fyrOJQbdhvUudjPGUOUL"
            + "BqVe+MCl1x//f/lgjYRun7r0r004eDq0VrkWycTyVRTL8lL/ZmUfjI0q1WeR+J+AOdR1rwZop70JWQ+arQ3UjLAAn+tJFASHV+i9"
            + "u1DyL+P54RBkPUgTvSRmZrEME1E/OXA184xT6C4S8p5naCAH9eJDNkXkRZeuwYh77vIiJewpJJIvrku4sQ+V1J4TeTpzGCKzHWsh"
            + "QbSBupnGkLadToCGvxwj8lmfi8nDCXpzYz1ki2CexkDUn7CmYwgPg9MwSFQom31vC2Ag8aiSHlycFDyaWyqBrMj4jtCNaRp+eT/v"
            + "pTzEd4Te/41yneGYA8R/WCP7O6UQ6siSgJIu3/hphNdY6vq+cSWM1KzJB3XeA8k/NiCmDGxPvUTcOvgSpimQaG6KoQlMfPKY8Rex"
            + "V8WSw+iRcz80337wFOIsqQ5Ygd0b3Q64RDjtcDvbZYNXledyRTtDx4P6EMH2P4Sj9YstjEj3JZiMHcqpIx1ukoFYU60T+fvrYhS+"
            + "EMA14to85HJJvoEFkLCMsLBvA1cxzZdgmS3oMF9obyoLRYYstF2f8yNyK597BWLsB+l1k+G/yNJnxpNnZ4wL10Yh/BH6/9aiyqQ5"
            + "rxc6vkDBGrZ72oSER/Y2z8RCLlbHSRZf6S1tncP7LTh6a1xVkrbd4knpd0eyr5EcKal+pGgD6UqDIdCsNVuEUK5lE1X9oc4uhzmZ"
            + "z8DUTUqYHXuvM2Z7qww5p2dZ+MQ7EE/NiaS/FXE4t1gQYAkhRi2W8Dd/h4/7IYvx5viFizoG1yfMIco7RGTWIKQ4bSV3G8PPxNkd"
            + "fBD6xOoSOpef/7tiR3uG6/6oW7HB8bP7kOY9ddXzUwvXqqV0PTqujVVGzdDPTw8sryCzFle6b1NJuVQqQKkl6aG1OneWnbZ7Kb7/"
            + "ShR3WdlyoTVjv29R7YuZ5mEKoclyV+NWczmhH6DKIdTeBBSNZf/V2daSX4wC6QFJDbH3SgmUvI80IHu9Wv7SBFfN/Kkg+pfKX/W+"
            + "McHK3REBbdmX0/nfJJe+042dWBqawtGd0W4dMS5UsQB0nnpKb0CvjWpB/UfzPECy4ytwHtPUnYX7GcKZTw1PLsYtJm0UJAqJFa+C"
            + "S5dmA2dO1ry0ZKveH8wlKlKnhtFClairsIAuZOzsRXtPqgur4AF51gvnNIHGKTORVEZOTyxCYRU3MKvm0m3ZTbI21MpSvX0j9L3A"
            + "JnezFjFvBlIof3hVLTUGp5u20flVUHuudXQboANy1+Pjd5rozLxdxMb6rVI946mxiNaiy1SgwKfPKz957Fk/Uz+Gne1e4+mBqZyk"
            + "tJMNRd9M7K/PAPxWi1VUnBTOs6rQJFPcKustPduG/QGVLIAnHXWy5LkA//zWUzG4X1nQO6pEGFRAIWmMHq2BL/7GbtzvuKf+ZRP7"
            + "9ie7vv6nvp8zBAsJsCM3Kta6JA1YdbgkSyIk1yhdfikP7F1ihdI9ELJ7jkVLx5TPUhCxNjkGcok24CaBgFYnpeZdLHA2Vlek1B7U"
            + "XLzbun1Q1XWFjz7+v6FvZd11jGk68r2pPy1FLJGtZrC8rTjeKo4L0WJfXl5K0PsTsmFjV68R2Uux8DdY563qgTaZ1WT3VXAoqYDR"
            + "8CO0IEo4WxDV+ZjCji3H5cFTB5BIZ9oi0/iwZmhxe+24VykYiAvgBHBHiKkpF+2RsD/Z/l98HQTGIhjrYv0dxx+Pd7lQ6Kf2U3Jw"
            + "5eeJouv+2JqksIqIMNvVnlW1jE+3LFIZqkzPgwwpP/8l0t/2GWHsVcS8PA72JIlpmyN26gKz159KaK66WX/o7PKxBzoMDM8uhz4o"
            + "o8o6fWJiaa+t45EEp4ctFoLsri48swlMadpvPn4zV/M9h3LkTBSt4PRc4RBaCgVZTu+Q0CghqKBY4/YkkkHVt1yim4RLqAV2Sj1S"
            + "PC/SPr17dgqz9axqvPHihKMUOTXIZoRCVJWVcEUwijD7NoR++MtulqGiOfBPp2aPmbPuuKrS323T+3jHBGX464Am7qtHaY4dPz5h"
            + "yK5z8gCULJfjtRcpXXKj7F5n1dfWbb442DWzWp+H+V1nXOtM5hglddhflYTpPBcG7bvSsZE1qDMzFuLQDvqXXEKea1EcLPUd609W"
            + "3w64p36eaWNqqwbVZlZqikNpmgK2XejLg9ZXz5Rm9EPBTu9tDLdd7w6iTSSVkIs2XJxw9FIc/iZJR6KY2ZG/PACKGeiRa34FHMWW"
            + "JY8r/fnrh9SdvuKXlFtbu5Bnvj5sv2cEXDfMT2sf5L5hiviryA1zp/hV8neZeMbv5CBgNMOO749Y21Y0qlyJKvIF9i7nb2jUxn/R"
            + "n9q29ASsZRkZdfkb+IgEkOHQL9ftcp1gNjemcoK/wTEHeMkK3TdRUj8tX8xNSLX4h8az++PKU6PAlRXiOJI4tZSbp5Djw629GRLv"
            + "YdOgwepUPsZ7u2tKwrtdGZCs1jfbZEHVui3ofUhE9M8iE0WQn5b28e9wMEcBrh03xdTvLwSEoLoy8GGvE1rkKN4ogK94Ki+abvNj"
            + "ZyRcjp+iX+9fTNWcxX2t0zeOIIUzET2SZmHnYe1otcu/jKUO/MkBp0KJYtu1rBSyck3WnoKhFkMJIZ7lHO0jbMPm94f8xB0996wc"
            + "f2itBiiNZA68i5j3NMLAI4ktOTrHADJeaeMoC9BgSBTzudf5V6Ivd2yAzN3jRpYB70NtYD2NgF0aSbGL7VpE8y/r6Qs8dE6zPsxV"
            + "iqDJp2HAAuIaPwQN1W1EjMBF/ggG3ugMYpFiYaGIrgtmTwaeR3icU5OKiXwF1UJEL4LwKvs/VERzfDISxA8OAZg1byfKcZcQ7bKH"
            + "XVfvFULsDFwjMmUXa066u2x+Avz7V7zjCD/kviTA4ZiNr6vGgVEY0lOW5xAuODOOz11DJI50Lwqj2k1LO8u+DkNMXEa53CrcMZvk"
            + "ZRquuosXMB0eABvpZmjEIWzcC+JZOLRrP5WMQFhAj8RK54X11YQ4jvTkcZbGpPHcK1WwEWlvsSfX2AxFsFkn1wDmOHEUK3/hrkRB"
            + "AoYbiqXAapW4NNpB0L6BewJDiC0pzSYAS+G9ILcwmrtTYyU31Fqqb15zC+3oZtcmNYNtXfBl8Mh/aNXcP/oF8ezJVZW7Brg2mQf/"
            + "aGQeRyvsGyTIHHZdnANueLKf7YQpqqdnFfaDSY2ZwRK+Rjo4BSA3VxbbLj+Ke/6Dr+ttu0Y9jDEGwq8y8bMkYqfUGolrYnEviz1m"
            + "EF50ZUhbQ/wT/pXEJg2MlpNfoWPdq5BTWK/6GWscw2kK8NYjCZBhtPxvVVed3t8bsCxoRmOvSOLNbtmLwpQJBDaMFW3qr6/SKMIy"
            + "VwEmDeTcd3AAO641Zej8axad+ME97+oiHayUHwLGo0rpPEYEIbUbBLGRG5cQUdnCToC7j0rrjjWAYpF1OSyhISErRwqw6/Ww4l85"
            + "zuWwnWCtUpw0QCK2myNIO0f7uZFVXqP5yv1qJcM41swL56W2Zr5jnQ3b4MDt6kLKtm5Zvesv5D31oQyCqQky3DCi1GoNwT3mnIxg"
            + "Tm/lBxTNrJuOCcv3MyDTZY3BR80a2RA6ktydMZ9qCBxn4wKYYx5DKjF9NPeHYgcVxTcIa3fZrvr02xtwBk1b8drgJuQih2FsTG+Z"
            + "Z/DL79VJALTjgCS8xhN1JxlvoQX6SFOgFTII+2tuAe3BI2RXJZC/tM2Dt2IrikYmpRRWAWXNk8mI/TuE2i7cDasEgLgQvznM8fJK"
            + "9k3W9hejkctyrBlOaMdpmO2XFm3yig9s3zHCaw5dpwkUgz5BCfgG5cj+AhAsW6ynuTOobQCHyPRB6Pf+QPvSC9i81HYsKgDl+p1F"
            + "UcnGSulyqyGbZEz6VLbjCyavEZtiktDjWhH5gtaFsGzs7Nahk2JPdZqio7W4/Ix3c1HLEfbWaSigN17EQU9SKPyK3QrCjESUreN4"
            + "9gYnLw13B8CM6oR1b+ig0NvPXlBLJVAjimDGuvUXskaQH5ftduiwvPg/lCNEiMqeiXyII99fR+9VVeHC55jw4Ma8C6pDmHs6z1ZH"
            + "rOwBoJf2kQAk53BDMfzdMYP46Kd7ZI+CjBBAYz+dRrqoIzwuufYEWFM2NCDLn1dJSGj03Hf3nwZY7gSDdqSQQxkxYL5AVPzTTZJz"
            + "GPDY3JfajiipYmwIIsvU/sRvPs6zk/PRDHuiqafO3i0rbOJDtY0hhfF+rwdCVzpn/w8/gxAmXaLMTCspKH7c3VutvPDM9RZq3MBv"
            + "Is70StGZ6U2JbhAqOpTKEugptEI8Agan5N7xXw38Ept9VF1p6+fe2qJFmxAr+gT91HJPCQA4jqFpe6xCP9L1oFZ/19gQiepidtpN"
            + "secKFGD7Ycd9v29pUPOBy2wuCpfQub+1XglUzXjpK4Zn1zwVETNnEY5ANx8JQOwWygOGivaTGmD1f9GlfFWuyRI1wzqQG5Zm3Of2"
            + "D00hlS93lzRJ7rTtXaq0Hq1g4J3nGge/3FlLCUFABjl97urkgyVnY9040AhFa2vO+exIgjNgxKQ6gazGq9uUdEHtVtD8DB/H5cjo"
            + "aqCdywAiUOTHT+p8qIZwsx1XJaq7aCkgKTV3Ks32Hy440a2ecBDCTgVAjJFF/6cA+SMkQEBMuystR+LS3T05dS3RdR8xjowIth/D"
            + "0ovutmUXzuHoPckDUyidEdVuWUFIQ0+Saw7wMyKrz6snUW2DArW5pjtwCWU6nd/NXzrWcWJQGGr8yAqmP/jsi8eYWx/WrBLA8CHJ"
            + "TiNqqRduz50VSL85D1w87iUiTa/gkkzbX/U2d/2QiZQfv90D+5AN9qCbluHmcKDP/tblVTA/dhJKCca6sH5Pmj/W6FPOkLIju5ah"
            + "luvG4cRzQqDIQMz4E/ZuPF7jul8wXpvIFHRGLaI7wUOcrKZl4SF2kSMFbX/hTgCX9YUmgY5xMMqqc+V0Y5S2kd2deRyUqXKtHubQ"
            + "WbzBkFaY5e05YtpeBb8aHcLeHrSt+gTJFiW07rcobs+fVL4kYDYuAoa8SiqDHLuMAUcPFmEt1fUlH4cp0q5pvaooLgZY6vryXxu+"
            + "fSU1xGKxWF1hJrobXRre13gzCHVwaxAjhuHGU7Xx6CIXzRlI2cnQXzDE6MImfP9awCpt2eO3UuT7UfD2NVkU9q99cBQaTHGedvm3"
            + "+ofVBRB8OIilc2p+ig8ned8LNMKO1EQ80sGgL4IE4x08H3XlxBWq00ZhEc2Ym9thsLr4VCKh+6yg3Ur8QaJ51cXX1QsV/euHQp01"
            + "Jp5LDl4CO/vTyy9qALAQqe9nNJKWOC5mEjWaTeTTPuFN5a2JbacHkhosWkoMaCLxWtT6VTuJpfE8gPwvGJaTY9hdyaohKMhIwkr7"
            + "yov9I8089nlDaZPwHfwo5ZImW2mpaeYg31bQaTRfNIEbcauIYcnmGakvV+uZs2NlPYihMPOwcim8oWzdefTwkCfFZL6UndB+FMv2"
            + "7sCN4t5Jsc+dbgrzhpw/Kfmgi9ivSLrlczI2Ef17Wz4x+UTCcaeWVBuTTR/hAdZK5Q21UM69nzro/oGC8ZxZmC36hbk3mWzDSiGN"
            + "EAmnJ0c2OesjXDaRTfEP5LI4yUYl6bZ++BHdx/qU/3wFxcf8dxJzJomfLKCAgChW4tZXNGKkn6iQQBfgEaNu2ID/+kF8xHPctbtb"
            + "ePo8tTQbSRxyL3eIpORQRBOSwANTps/wu8czN0mvoH6+zhNqObVM0z2hRw9ndkHcXdnScGIZ6w+b4ARWYtbmeU0Z4xRdrKRKks77"
            + "bbfGaZQPj4baTcEqM0Vz6c0MPNDyHAkfU6gqr6MUvrDWbcqDogTd3ON90O7+G25rFN1fCABQdTUEP7lmH8ZDAO+X2STiqXLIAtwb"
            + "SElWF6MD9Grv9I/Jf9VUb0Nm+TWsaH1AQc/t9b3ES3UoTF+6fPV+AOQbTYx/z63vK1Hbn6Cwds9wNl3spkk37CDq+sGt8if0/k/C"
            + "t+jpssg56DSontAyN1L+pw8jhwmjblfnQtqq3I6u7EGVbWzYuM181GlguT6WlLFLJVJ4K9PlrEWXQ//6h6SVkJj8sXO432q18BCJ"
            + "a2Hsd3Q5byRjO7PVORysLe+oDS5/dDSVDlfwFqWXLvxR/hKvslNw8G1xRS3GexBe6tGfHleh2X5HPYzKOdFb25BUbejqKCcFRo6v"
            + "z90kgJkuHnVBFrrYr8QAd3INUSG6z3z0FUvGe2wH72H/dDBsuRJI1DDmOEOwnZpt+kelQZy874ItPGoPWCd5mIKG1VnoQqCXSA1l"
            + "4iTXyCy4hHXBV2K3F3mfRHugAFfg6ruDeXGSqD4EeQ98uDdvhjt2pbv+45hXk6VbYNcCtzHv+xZkA3YjILnWMaV7yDLgIst5CgMF"
            + "2ukDSY0VcannjsqMRui+eegpSgwACgodhcZTLtUCijN24Mdt/ALp0G9ulWs1J7OgRNLwQemXhRxOEw0o4ZFEDhE7El5yTgMcjJNS"
            + "6f83EEi58eQOp2MYMRJzNUGSi08L1RxG4+FpfIn4SK9kUtNgww9+Wa9weUriWvCpBW901REh6iReOpK65E13G09bInEu0RuPJRFw"
            + "LtTLoH9Y7TqBUtftpspEtcG0uPBxWl/Aj3mcIvNO/RzXFkF6MyQGhdtaGEIsB7j2a9othr2zmHXtLUPIJZsMjcle8g9vfDGYJ9KT"
            + "Qvkm7buE+eyRf3jcrPhuGE95B2P5t742L6CjSJuXNOvWmDM7kV0Fk7nJG0NzVQj+b5trW1AGbcDh6jf8yzCz7yc1JdewoPOkSZMP"
            + "aZ6KeKuhfZgggC8kJ1yj2BiHQo2e74cfg0LlmSz1HZPHXgYGUkb+Y3XRhcCOQm8tqLVSi1tpXwiBtoPwfI42+cIaSVszpsca7cLu"
            + "wzKScHcD1DIxgJNiH4rw+svNm3XyiWcLF1Xuv4F1wWx8z6bpDayvM6qlpCCNOJzRFZlpocaWOakDohj67ETSYppATRd+QfqzP7MK"
            + "MoJPyQ0ysT1S/OCWsjF3N9g2cA42Mor7CSCscNllykJG6l/fopCBd+asNDOvMVh9Vk6XB+HABR9iZ4LLKOAb0AO9Djt94yDH6jKA"
            + "Po7TMLqjRE0EVd6VuxZmBJcAdrPZzu1aAI6pZgHpT/iM4rv6m6QHqKJ6NhWGAFsZq/ax3JW4vhqdUHurDWd+PD7u3V0N3/bk6rfG"
            + "LElU6Oyc68I3GMu5HOHcz86OQyJzTdR+vkwztIYUD6/U0a2w7RW5IVOs2hxLWAiAdSd65VBkrfS+BKuEW7XtSnZh9iQ3jr57Xw1Z"
            + "ONm1sCoKSzQ9iU9wUcwW7GnHq+8tL33PAV9DSPRugcZAYJZ92uqENmJdwcyvErWQ5fxztu4A/AjXCJKUTfdpwQZWM72Oe+wEYuWc"
            + "HMBd57QdgM5lXt9U22fapGqtsq6v1OHi6pnPPpVE226IU0NZ3tGLz7qo7obe7PNgaTcQ3dXthWhmFsDvGqYOidbgeXb/DUGK/3BT"
            + "MDmt/W7EbqUBFJPtIUO622rbv4DN7B+9I1u/ZCqb5spyehpH83Jzmg6Gcm1pLSynETTMsBUuzcRd0HGYjv/8aXOmhvpdbSDKSHof"
            + "l2+syANQ4Bkyopj3keI2YkMnqx67i2pPwIXcjZtv3PYT6pKR4yQLC68F5JmRX37Uz4ECFwfJR13E+KCyz3PL5C+q6zbleHHXW7yl"
            + "vnIpG0KodGFmhrpXfeAXKAN3b21TaTWaNSxG0l+RjZEBc1/w17Hdiz95Vnl5Xtsb6XfbRo2FPh7/XIvA1JpOQRbEHnHAkWA9aHd6"
            + "v8JpyXmPFUBKIcLkRe6MfGeKBIbBO7zxZ3yi+8VObEsjkp7FTjhw4uv4embLGs8L9p9b/i5WH8x53JIM0t/CPszoGAm/DHglZsZc"
            + "cw/wHv/haAAa/kTE4EMslcdG4oYMCAjbNfGzWNH8KEUnVvypCc0Czj20DdWiIYBB/74slSb247IFNx4Wxah9Yj/gTgD3IXffXKqs"
            + "Wrun22xdKRsPJXt0I5M1T/a3NELb/NfC0Iy84oyeoqil6f1feAuJaQuGUXsYbjh6DIisNoVQAE+crLcWsQTcgjxdLa3eyATU+rte"
            + "2s9GR7nc966HDLZcl13tuKXj08/6wsC7XHOHlg+BrIlqxlgixvnB+EqRKdT0vfNOkWzSB4AudAKFx6+X/y5SUhzhzb+3yWWcYipz"
            + "5WKjX9yMiqKTVLG+qPQleolFdUumSJ1EvvDtRSe/rOAUbjV6zmpPQg7aJnxQPM70MPKjQEBxRIld2QsPGN3oSIM30G5IM/wIDd65"
            + "K6UQzwwtU88Kk3JNv3kh2AD47eVFfQISnZU/lM6d2lEOYFF/ZB6LYdz57xGw2cKirZv4SJbBDpeZstzinzrjlUhItr02zrWwwkqz"
            + "vjJacnnevTWQJmTVSnk/Ef7F0zq2QfS0+C2APK5gyEcYcPuXVG0U0HJZ+IyIByZOFTZhGn8C+ybnf56jwLZrzkdcP+/miP8ms9v4"
            + "xo3qSHGK/9LEShoC+26cR1Rzuh5UJNWKxo96D9bvVcQBv9hREon9xWE6QmOicsX3bMxbmwl8VBcGllSxk7Zr+cgh3cqCT8AlBSJ/"
            + "B3FZI1hQm7qOZ91H6cM8OIvngz0+XsFfCmhBZyRAxz9HVGEo0/euae+sX4RvXW5iu7U0N+cwoeeAjUgto+RDdnU+vlliWXT9e73l"
            + "AeolZnHvhg21AgAi4ns2p4kUqe3hBQy/WVIdaoq8QEsSSg/uFrTku5fEFrsSF9JYqidpsEH/4t89nuS8pYmvxLIx4D6EEKKMAmv3"
            + "TLDm7IgPysbQDMOMMgtiaDLeE2EkNg+0vHCAGxew/6bHTjGuIrMeAshlLdSBdi1xNXvUiI15Ue65DSGPLBGM2lS9hJ8tb8l1bbh3"
            + "c9W1AVnjHhRjg5JfcawyoOMWdCoLU26qZMr3nwGdxLzHfvBxzpBlgXefJil2AAAAApLaukdwsVM+e8Lu6jcuJPwWPebtHfhrOR3g"
            + "5SyTbK2iXHDsuAisyTvEqrfObNcxOtf4Cxy53+p8P0ShfcYYaZ5vspJyf96hUfZgiCNKdDZCNiut1KoqmfElp8SjgJaK7+uXKBDT"
            + "VbVyOY5PUnoHKXcAFse/esJVAMaEn6ywrS8tAtXaDRJWajUpdAPKH6Gfjr9RIiditfTDhS91Yfk4IrNlF4xOr86VVKGJewIIXuwE"
            + "ddzb3J5+QfGY7MxKZm7zX2bNc27prYqbvmzPt/2g4notQ5ysQAiNfDRVR8JtVjRxEZqTQ2zcPMO5iy3dLm4qEqNvO+aFr4FcAl4G"
            + "eFbkWDi2WSeDTroIzeplcKoBt0nJVxSMCtBtbyny6e5YNhJqOTWwiWEyarIB3NCbEzsxzN+NhlrmOz6ouirx5CtniBnRbmXP1aaw"
            + "ZfNQZuRdePPxKUegPaVeLT4kopXNzBFMTVCiPQAG+90CXr1RENMVqs8ia3u58FqNyPPpeunfTy/cWQJhNEsxT1sPRf2BxjEs6CuK"
            + "bY0cgSFcUkLZytLwNatJpUmRPxV4/RA47aU3iVY5W96aMPN1StERDRvgAasidQnFs/lb72Y05hIkAcdlML8cHPJkj33oY4G+11qb"
            + "TMxWKsFbwLe7yFZ0Ov3JAhfBrP5eCDH+BPZCX0tTp16QGS13bfgOolU6mTn0jIKjV9Rq5JZ36mHL6CWNJtOVR3LYu93dJ+Ue1MG1"
            + "U+SYaelfl85p71MqfjrnXSq4zalu+UvOKHk4ABMkj01M7lInior8QnbR/f3M+M6t/FKcHtON7vFU3Fuw25+HDhmSEMwsZG2TRzKn"
            + "dgJHUCorsdqpCLfocT/x/r/c2X9p5PMcbkwExpAh8mbnoYvCzpV30OqX2+NZ5bQE8sJbkpsFguSRZ7M8nUDpRasiBBfuLGt38tLB"
            + "HgGJLw0oCU9EDxAJn7paS/sT9oVEMM34baRfD9Mb/ZE7V0NmsXjlh9oq/WSWWaevJEDNj1RkmqONvN6xBJsUNzZiM27arVGgjQJU"
            + "2XTHalOWnd1lgABKoBfzitK4x7Nfx9ovObte5vPYb8jAQWJu8bazpCVDSnlMXC6EIcOBlzJpnhOhuzHi+4KBRifynO+uCds5XjSS"
            + "6SBc3q5UGk0qAny5do+dtmiTD7BSSRlTeePhWscLXrJUFjY12bHcO5OKPFCvvGaLNOUlKWcCt9ZP8qvOWWYZgaeKDnI2hduuj+lc"
            + "Gz8rJAHzQa7RI9ct1tCzTxuCwL9EKUn+pphPeMa1wGq4Lmxd7hfLVeUGsLqPk9ZGHC+3qf+hPq7G2sPE0BzPEALQ0BBVAVh8Sv/F"
            + "JoDHH/sDxNKUtSpHUSVQdMEAAUSlzS7Z4Wz5gbwegjNHG8Gzg18ABNrBTwACXFphRYCAd5InydhGl1/wNm37v8mHe89YMdM54bLT"
            + "nL/mD0HdlKOqLNtS+zfUVPolL/1jkEvwQvY6Au9kTMBjXrCNBWAXIPnfAiHcE/PNXRo9YGOxTG8cYgWuSobxdKmGpCOtclBNopfT"
            + "mzB7uM6iXttj2kz7z5ZXWhDNztqarWR5+JmF28MdMQZ/8FLjwQcM54l8ManHmQDayOjdfGhHx7SL5KwlveGyAt3JP2tK7SDDMkSs"
            + "dsfPcPaqTlV/cq7twPqnT+VuxPSbax+UQhAVdKKnRhCde8b0MeSfuomXJ4rUN4pQL/fBIRnpoT2FdEszyh9n10UUVum7St6eLkM7"
            + "KUmh90ziZ+ak7IOkMCjAAAMS9FxKGrlZZTVDvmMo4py5m5lDmS4966tZA6Mwh4h7nBRDkaqdZpbDNhqBa2n1/JlFTiz9YHY3e6Op"
            + "nihLtU0E0ibx5N6GVI8Bzke8hqobPp50P5vv4KEihrubsSe9ETzD3zetjzdbfTWxSrjxwAAAAAAAAA==";
}
