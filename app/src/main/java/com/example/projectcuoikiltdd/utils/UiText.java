package com.example.projectcuoikiltdd.utils;
import android.content.Context;
import android.view.*;
import android.widget.*;
import org.json.JSONObject;
public final class UiText {
    private static JSONObject english;
    private static synchronized JSONObject dictionary(Context c){
        if(english==null)try(java.io.InputStream in=c.getAssets().open("ui-en.json");java.io.ByteArrayOutputStream out=new java.io.ByteArrayOutputStream()){
            byte[] b=new byte[8192];int n;while((n=in.read(b))!=-1)out.write(b,0,n);english=new JSONObject(out.toString("UTF-8"));
        }catch(Exception e){english=new JSONObject();}
        return english;
    }
    public static boolean isEnglish(Context c){return "en".equals(c.getSharedPreferences("preferences",0).getString("language","vi"));}
    public static Context localizedContext(Context context) {
        var config = new android.content.res.Configuration(context.getResources().getConfiguration());
        config.setLocale(isEnglish(context) ? java.util.Locale.ENGLISH : java.util.Locale.forLanguageTag("vi"));
        return context.createConfigurationContext(config);
    }
    public static String get(Context c,String value){return value!=null&&isEnglish(c)?dictionary(c).optString(value,value):value;}
    public static String original(Context c,String value){
        var d=dictionary(c);java.util.Iterator<String> keys=d.keys();while(keys.hasNext()){String key=keys.next();if(value.equals(d.optString(key)))return key;}return value;
    }
    public static void translate(Context c,View view){
        if(!isEnglish(c))return;
        if(view instanceof TextView){TextView text=(TextView)view;
            if(!(view instanceof EditText)){String value=text.getText().toString(),translated=get(c,value);if(!value.equals(translated))text.setText(translated);}
            CharSequence hint=text.getHint();if(hint!=null){String translated=get(c,hint.toString());if(!hint.toString().equals(translated))text.setHint(translated);}
        }
        if(view instanceof ViewGroup){ViewGroup group=(ViewGroup)view;for(int i=0;i<group.getChildCount();i++)translate(c,group.getChildAt(i));}
    }
}
