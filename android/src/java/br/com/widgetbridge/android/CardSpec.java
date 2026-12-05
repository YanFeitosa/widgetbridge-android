package br.com.widgetbridge.android;

import org.json.JSONException;
import org.json.JSONObject;

final class CardSpec {
    final long version;
    final String title, subtitle, style, variant;

    private CardSpec(long version, String title, String subtitle, String style, String variant) {
        this.version = version;
        this.title = title;
        this.subtitle = subtitle;
        this.style = style;
        this.variant = variant;
    }

    static CardSpec parse(String raw) throws JSONException {
        JSONObject o = new JSONObject(raw);
        Object v = o.opt("version");
        if (!(v instanceof Integer || v instanceof Long) || ((Number)v).longValue() < 0)
            throw new JSONException("Versão inválida.");
        String title = text(o, "title", 64, false);
        String subtitle = text(o, "subtitle", 120, true);
        String style = text(o, "style", 8, false);
        String variant = text(o, "variant", 10, false);
        if (!(style.equals("light") || style.equals("dark")) || !(variant.equals("avatar") || variant.equals("card")))
            throw new JSONException("Layout inválido.");
        return new CardSpec(((Number)v).longValue(), title, subtitle, style, variant);
    }
    private static String text(JSONObject o, String key, int limit, boolean empty) throws JSONException {
        Object value = o.opt(key);
        if (!(value instanceof String)) throw new JSONException("Texto inválido.");
        String text = ((String)value).trim();
        if ((!empty && text.isEmpty()) || text.length() > limit || text.codePoints().anyMatch(c -> Character.isISOControl(c) ||
            (c >= 0x202a && c <= 0x202e) || (c >= 0x2066 && c <= 0x2069))) throw new JSONException("Texto inválido.");
        return text;
    }
}
