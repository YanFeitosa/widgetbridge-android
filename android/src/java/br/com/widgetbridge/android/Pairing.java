package br.com.widgetbridge.android;

import java.net.URI;

final class Pairing {
    private static final String PREFIX = "jackwidgets:v1:";
    final String endpoint, token;
    private Pairing(String endpoint,String token) { this.endpoint=endpoint; this.token=token; }

    static Pairing parse(String raw,String defaultEndpoint) {
        if(raw==null || raw.length()>512) return null;
        String code=raw.trim();
        if(code.matches("[a-f0-9]{64}") && validEndpoint(defaultEndpoint))
            return new Pairing(defaultEndpoint,code);
        if(!code.startsWith(PREFIX)) return null;
        String[] parts=code.substring(PREFIX.length()).split("\\|",-1);
        if(parts.length!=2 || !validEndpoint(parts[0]) || !parts[1].matches("[a-f0-9]{64}")) return null;
        return new Pairing(parts[0],parts[1]);
    }
    static boolean validEndpoint(String s) {
        if(s==null || s.isEmpty() || s.length()>300) return false;
        try {
            URI uri=URI.create(s);
            String host=uri.getHost();
            return "https".equals(uri.getScheme()) && host!=null &&
                host.matches("[a-z0-9](?:[a-z0-9-]*[a-z0-9])?(?:\\.[a-z0-9](?:[a-z0-9-]*[a-z0-9])?)+\\.workers\\.dev") &&
                uri.getRawAuthority().equals(host) && "/v1/widget".equals(uri.getRawPath()) &&
                uri.getRawQuery()==null && uri.getRawFragment()==null;
        } catch (IllegalArgumentException e) { return false; }
    }
}
