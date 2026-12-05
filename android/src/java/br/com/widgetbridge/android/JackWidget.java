package br.com.widgetbridge.android;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.os.Build;
import android.os.Bundle;
import android.util.SizeF;
import android.widget.RemoteViews;
import java.util.LinkedHashMap;
import java.util.Map;

public final class JackWidget extends AppWidgetProvider {
    static void updateAll(Context context) {
        AppWidgetManager m=AppWidgetManager.getInstance(context);
        if(m!=null) new JackWidget().onUpdate(context,m,m.getAppWidgetIds(new ComponentName(context,JackWidget.class)));
    }
    @Override public void onUpdate(Context c,AppWidgetManager m,int[] ids) {
        for(int id:ids) render(c,m,id,m.getAppWidgetOptions(id));
    }
    @Override public void onAppWidgetOptionsChanged(Context c,AppWidgetManager m,int id,Bundle options) {
        render(c,m,id,options);
    }
    private void render(Context c,AppWidgetManager m,int id,Bundle sizes) {
        CardSpec spec=WidgetSync.current(c);
        Intent click=new Intent(c,spec==null ? SetupActivity.class : OpenJackActivity.class);
        PendingIntent tap=PendingIntent.getActivity(c,id,click,PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
        RemoteViews avatar=new RemoteViews(c.getPackageName(),R.layout.widget_avatar);
        avatar.setOnClickPendingIntent(R.id.card,tap);
        if(spec!=null && spec.variant.equals("avatar")) {
            m.updateAppWidget(id,avatar);
            return;
        }
        RemoteViews wide=new RemoteViews(c.getPackageName(),R.layout.widget_card);
        boolean light=spec!=null && spec.style.equals("light");
        String title=spec==null ? c.getString(R.string.placeholder_title):spec.title;
        String subtitle=spec==null ? c.getString(R.string.placeholder_subtitle):spec.subtitle;
        wide.setInt(R.id.card,"setBackgroundResource",light ? R.drawable.card_light : R.drawable.card_dark);
        wide.setTextColor(R.id.card_title,light ? 0xff25202a : Color.WHITE);
        wide.setTextColor(R.id.card_subtitle,light ? 0xff5b4359 : 0xffe4c7de);
        wide.setTextViewText(R.id.card_title,title);
        wide.setTextViewText(R.id.card_subtitle,subtitle);
        wide.setContentDescription(R.id.card,title+(subtitle.isEmpty()?"":". "+subtitle));
        wide.setOnClickPendingIntent(R.id.card,tap);
        if(Build.VERSION.SDK_INT>=31) {
            Map<SizeF,RemoteViews> variants=new LinkedHashMap<>();
            variants.put(new SizeF(40f,40f),avatar); variants.put(new SizeF(96f,40f),wide);
            m.updateAppWidget(id,new RemoteViews(variants));
        } else {
            int width=sizes.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH,110);
            m.updateAppWidget(id,width>0 && width<96 ? avatar:wide);
        }
    }
}
