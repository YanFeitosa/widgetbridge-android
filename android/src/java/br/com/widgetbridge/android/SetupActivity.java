package br.com.widgetbridge.android;

import android.app.Activity;
import android.app.AlertDialog;
import android.appwidget.AppWidgetManager;
import android.content.ComponentName;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.graphics.Color;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.method.LinkMovementMethod;
import android.text.style.ClickableSpan;
import java.text.DateFormat;
import java.util.Date;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class SetupActivity extends Activity {
    private final Handler ui=new Handler(Looper.getMainLooper());
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private boolean busy, visible;
    private EditText code;
    private TextView state, hint, cardTitle, cardSubtitle;
    private LinearLayout sample;
    private Button connection;
    private TextView copyGuide;

    private final Runnable whileOpen=new Runnable(){
        public void run() {
            if(!visible) return;
            if(WidgetSync.paired(SetupActivity.this) && !busy) request(false);
            ui.postDelayed(this, 8000);
        }
    };

    private int dp(int v) { return Math.round(v*getResources().getDisplayMetrics().density); }
    private TextView label(String value, int color, int size) {
        TextView t=new TextView(this);t.setText(value);t.setTextColor(color);t.setTextSize(size);
        return t;
    }
    private Button button(LinearLayout host,String label) {
        Button b=new Button(this);b.setText(label);b.setAllCaps(false);
        host.addView(b,new LinearLayout.LayoutParams(-1,-2));
        return b;
    }
    @Override public void onCreate(Bundle saved) {
        super.onCreate(saved);
        getWindow().setStatusBarColor(0xff14121a);
        getWindow().setNavigationBarColor(0xff14121a);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);scroll.setBackgroundColor(0xff14121a);
        LinearLayout page=new LinearLayout(this);
        page.setGravity(Gravity.CENTER_HORIZONTAL);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(dp(28),dp(28),dp(28),dp(28));
        scroll.addView(page);
        TextView heading=label("WidgetBridge",Color.WHITE,30);
        page.addView(heading);
        hint=label("Piloto privado • um card por vez",0xffd1c3d8,14);
        page.addView(hint);
        sample=new LinearLayout(this);sample.setOrientation(LinearLayout.VERTICAL);
        sample.setBackgroundResource(R.drawable.card_dark);
        sample.setPadding(dp(16),dp(12),dp(16),dp(12));
        LinearLayout.LayoutParams card=new LinearLayout.LayoutParams(-1,-2);card.setMargins(0,dp(20),0,dp(12));
        page.addView(sample,card);
        cardTitle=label("",Color.WHITE,16);sample.addView(cardTitle);
        cardSubtitle=label("",0xffe4c7de,14);sample.addView(cardSubtitle);
        code=new EditText(this); code.setHint("Código privado de conexão");
        code.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_PASSWORD|InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        code.setSingleLine(true);code.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
        page.addView(code,new LinearLayout.LayoutParams(-1,-2));
        connection=button(page,"Conectar");
        state=label("",0xffd1c3d8,14);state.setPadding(0,dp(14),0,0);
        state.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        page.addView(state);
        copyGuide=label("",0xffb7caff,14);
        copyGuide.setGravity(Gravity.CENTER);
        copyGuide.setPadding(0,dp(18),0,dp(6));
        SpannableString copyText=new SpannableString("Copiar instruções para colar no ChatGPT");
        copyText.setSpan(new ClickableSpan(){
            @Override public void onClick(View widget) {
                ClipboardManager clipboard=getSystemService(ClipboardManager.class);
                if (clipboard==null) return;
                String prompt="Quero instalar o WidgetBridge Android. Abre o guia "+BuildConfig.SKILL_GUIDE+
                    " e segue só o passo a passo de instalação na minha própria conta. Não peça tokens administrativos no chat. "+
                    "Se não tiver acesso pra executar alguma etapa, diga qual e mostre o próximo passo.";
                clipboard.setPrimaryClip(ClipData.newPlainText("WidgetBridge Android",prompt));
                Toast.makeText(SetupActivity.this,"Copiado. Cola o texto no ChatGPT.",Toast.LENGTH_SHORT).show();
            }
        },0,copyText.length(),Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        copyGuide.setText(copyText);
        copyGuide.setMovementMethod(LinkMovementMethod.getInstance());
        copyGuide.setLinkTextColor(0xffb7caff);
        page.addView(copyGuide);
        connection.setOnClickListener(v->{
            if(!WidgetSync.paired(this)) { request(true); return; }
            new AlertDialog.Builder(this).setMessage("Desconectar e limpar o card neste celular?")
                .setNegativeButton("Cancelar",null).setPositiveButton("Desconectar",(d,w)->{
                    if(busy) return;
                    busy=true; redraw("Desconectando…");
                    worker.execute(()->{WidgetSync.disconnect(getApplicationContext());ui.post(()->{
                        if(isDestroyed())return;busy=false;redraw("Desconectado.");});
                    });
                }).show();
        });
        setContentView(scroll); redraw(null);
    }

    private void request(boolean pairing) {
        if(busy) return;
        String supplied=pairing?code.getText().toString().trim():"";
        busy=true;
        if(pairing) redraw("Conectando…");
        worker.execute(()->{
            Contextless result=new Contextless(pairing ? WidgetSync.pair(getApplicationContext(),supplied)
                : WidgetSync.fetch(getApplicationContext()));
            if(result.error==null && !WidgetSync.schedule(getApplicationContext()))
                result.error="Atualização em segundo plano indisponível. O app atualiza enquanto estiver aberto.";
            ui.post(()->{
                if(isDestroyed()) return;
                busy=false;
                boolean connected=pairing && WidgetSync.paired(this);
                if(connected) code.setText("");
                redraw(result.error);
                if(connected && visible) askToPin();
            });
        });
    }
    private void askToPin() {
        AppWidgetManager m=AppWidgetManager.getInstance(this);
        ComponentName provider=new ComponentName(this,JackWidget.class);
        if (m==null || m.getAppWidgetIds(provider).length!=0) return;
        try {
            if(m.isRequestPinAppWidgetSupported() && m.requestPinAppWidget(provider,null,null)) return;
        } catch (RuntimeException ignored) { }
        state.setText("Para adicionar: segura a tela inicial, toca em Widgets e procura "+getString(R.string.app_name)+".");
    }
    private static final class Contextless { String error; Contextless(String error){this.error=error;} }
    private void redraw(String message) {
        boolean connected=WidgetSync.paired(this);
        CardSpec card=WidgetSync.current(this);
        sample.setVisibility(card==null ? View.GONE:View.VISIBLE);
        if(card!=null) {
            boolean light=card.style.equals("light");
            sample.setBackgroundResource(light?R.drawable.card_light:R.drawable.card_dark);
            cardTitle.setTextColor(light?0xff25202a:Color.WHITE);
            cardSubtitle.setTextColor(light?0xff604860:0xffe4c7de);
            cardTitle.setText(card.variant.equals("avatar")?"Só avatar":card.title);
            cardSubtitle.setText(card.variant.equals("avatar")?"Atalho visual para o ChatGPT":card.subtitle);
        }
        code.setVisibility(connected?View.GONE:View.VISIBLE);
        connection.setText(connected?"Desconectar":"Conectar");
        connection.setEnabled(!busy);
        copyGuide.setVisibility(connected?View.GONE:View.VISIBLE);
        if(message==null) {
            long synced=WidgetSync.state(this).getLong("synced_at",0);
            message=connected && synced>0 ? "Segura a tela inicial para adicionar pelo menu Widgets, se necessário.\nÚltima sincronização: "+
                DateFormat.getTimeInstance(DateFormat.SHORT).format(new Date(synced))+
                (card==null?"":" · revisão "+card.version)
                : "Cole o código gerado pelo teu assistente. Este app não lê teu Gmail.";
        }
        state.setText(message);
    }
    @Override public void onResume() {
        super.onResume();visible=true;
        if(!busy) redraw(null);
        ui.post(whileOpen);
    }
    @Override public void onPause() {visible=false;ui.removeCallbacks(whileOpen);super.onPause();}
    @Override public void onDestroy() {worker.shutdownNow();ui.removeCallbacksAndMessages(null);super.onDestroy();}
}
