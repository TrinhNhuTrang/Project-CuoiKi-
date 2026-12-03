package com.example.projectcuoikiltdd;
public class LocalizedActivity extends androidx.appcompat.app.AppCompatActivity {
    @Override protected void attachBaseContext(android.content.Context base){
        String code=base.getSharedPreferences("preferences",0).getString("language","vi");
        android.content.res.Configuration config=new android.content.res.Configuration(base.getResources().getConfiguration());
        config.setLocale(java.util.Locale.forLanguageTag(code));super.attachBaseContext(base.createConfigurationContext(config));
    }
    @Override public void onContentChanged(){
        super.onContentChanged();
        android.view.View root=findViewById(android.R.id.content);
        if(root!=null)root.getViewTreeObserver().addOnGlobalLayoutListener(()->com.example.projectcuoikiltdd.utils.UiText.translate(this,root));
    }
}
