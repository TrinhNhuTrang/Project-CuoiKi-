package com.example.projectcuoikiltdd.utils;
import android.content.*;
import android.net.Uri;
import java.io.*;
public final class DataExport {
    private DataExport(){}
    public static void trips(android.app.Activity a){
        com.example.projectcuoikiltdd.data.database.AppDatabase.databaseWriteExecutor.execute(()->{
            try{
                File dir=new File(a.getCacheDir(),"exports");dir.mkdirs();File file=new File(dir,"lich-trinh.csv");
                try(android.database.Cursor c=a.getContentResolver().query(Uri.parse("content://com.example.projectcuoikiltdd.travel/trips"),null,null,null,null);Writer out=new OutputStreamWriter(new FileOutputStream(file),java.nio.charset.StandardCharsets.UTF_8)){
                    out.write("\ufeff");if(c==null)throw new IOException("Chưa đọc được dữ liệu");
                    for(int i=0;i<c.getColumnCount();i++){if(i>0)out.write(",");out.write(quote(c.getColumnName(i)));}out.write("\n");
                    while(c.moveToNext()){for(int i=0;i<c.getColumnCount();i++){if(i>0)out.write(",");out.write(quote(c.isNull(i)?"":c.getString(i)));}out.write("\n");}
                }
                Uri uri=androidx.core.content.FileProvider.getUriForFile(a,a.getPackageName()+".files",file);
                Intent intent=new Intent(Intent.ACTION_SEND).setType("text/csv").putExtra(Intent.EXTRA_STREAM,uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                intent.setClipData(ClipData.newRawUri("Lịch trình",uri));
                a.runOnUiThread(()->a.startActivity(Intent.createChooser(intent,"Xuất lịch trình")));
            }catch(Exception e){a.runOnUiThread(()->android.widget.Toast.makeText(a,"Chưa xuất được dữ liệu",android.widget.Toast.LENGTH_LONG).show());}
        });
    }
    private static String quote(String s){if(s.startsWith("=")||s.startsWith("+")||s.startsWith("-")||s.startsWith("@"))s="'"+s;return "\""+s.replace("\"","\"\"")+"\"";}
}
