package br.com.widgetbridge.android;

public class PairingTest {
    public static void main(String[] args) {
        String token="ab".repeat(32);
        String endpoint="https://my-widget.account-name.workers.dev/v1/widget";
        Pairing p=Pairing.parse("jackwidgets:v1:"+endpoint+"|"+token,"");
        verify(p!=null && endpoint.equals(p.endpoint) && token.equals(p.token),"valid code");
        verify(Pairing.parse(token,"")==null,"portable APK requires URL in code");
        verify(Pairing.parse(token,endpoint)!=null,"compatibility for existing personal installations");
        for (String bad: new String[]{
            "http://my-widget.account-name.workers.dev/v1/widget",
            "https://my-widget.account-name.workers.dev.evil.test/v1/widget",
            "https://localhost/v1/widget",
            "https://attacker@my-widget.account-name.workers.dev/v1/widget",
            endpoint+"?in=query", endpoint+"#fragment", endpoint+"/", endpoint.replace(".dev/",".dev:8443/")}) {
            verify(Pairing.parse("jackwidgets:v1:"+bad+"|"+token,"")==null,"invalid URL: "+bad);
        }
        verify(Pairing.parse("jackwidgets:v1:"+endpoint+"|bad-token","")==null,"invalid token");
        verify(Pairing.parse("jackwidgets:v1:"+endpoint+"|"+token+"|extra","")==null,"invalid extra field");
        System.out.println("Pairing contract passed.");
    }
    static void verify(boolean condition,String detail){ if(!condition) throw new AssertionError(detail); }
}
