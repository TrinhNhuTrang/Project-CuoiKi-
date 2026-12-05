package com.example.projectcuoikiltdd.utils;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.widget.ImageView;
import java.io.*;
import java.util.*;
import org.json.JSONArray;
public final class PhotoStore {
    private PhotoStore(){}
    public static String importPhoto(Context c,Uri uri) throws IOException {
        String type=c.getContentResolver().getType(uri);
        if(type==null||!type.startsWith("image/")) throw new IOException("Vui lòng chọn ảnh");
        File dir=new File(c.getFilesDir(),"photos"); if(!dir.isDirectory()&&!dir.mkdirs())throw new IOException("Không tạo được thư mục ảnh");
        File temp=File.createTempFile("pick",".tmp",c.getCacheDir());
        try {
            try(InputStream in=c.getContentResolver().openInputStream(uri);OutputStream out=new FileOutputStream(temp)){
                if(in==null)throw new IOException("Không đọc được ảnh");
                byte[] b=new byte[8192];int n,total=0;
                while((n=in.read(b))!=-1){total+=n;if(total>20*1024*1024)throw new IOException("Ảnh tối đa 20 MB");out.write(b,0,n);}
            }
            BitmapFactory.Options opts=new BitmapFactory.Options();opts.inJustDecodeBounds=true;BitmapFactory.decodeFile(temp.getPath(),opts);
            if(opts.outWidth<=0||opts.outHeight<=0)throw new IOException("Ảnh không hợp lệ");
            opts.inSampleSize=1;while(Math.max(opts.outWidth,opts.outHeight)/opts.inSampleSize>1600)opts.inSampleSize*=2;
            opts.inJustDecodeBounds=false;Bitmap bitmap=BitmapFactory.decodeFile(temp.getPath(),opts);
            if(bitmap==null)throw new IOException("Không mở được ảnh");
            File dest=new File(dir,UUID.randomUUID()+".jpg");
            try(OutputStream out=new FileOutputStream(dest)){if(!bitmap.compress(Bitmap.CompressFormat.JPEG,85,out))throw new IOException("Không lưu được ảnh");}
            finally{bitmap.recycle();}
            return Uri.fromFile(dest).toString();
        }finally{temp.delete();}
    }
    public static ArrayList<String> decode(String raw){
        ArrayList<String> result=new ArrayList<>();if(raw==null||raw.trim().isEmpty())return result;
        try{JSONArray a=new JSONArray(raw);for(int i=0;i<Math.min(5,a.length());i++){String v=a.optString(i);if(!v.trim().isEmpty())result.add(v);}}
        catch(Exception e){if(raw.startsWith("content:")||raw.startsWith("file:"))result.add(raw);}
        return result;
    }
    public static String encode(List<String> paths){return new JSONArray(paths).toString();}
    public static void show(ImageView view,String path){
        view.setTag(path);view.setImageResource(android.R.drawable.ic_menu_gallery);
        com.example.projectcuoikiltdd.data.database.AppDatabase.databaseWriteExecutor.execute(()->{
            Bitmap image=null;
            try(InputStream in=view.getContext().getContentResolver().openInputStream(Uri.parse(path))){
                BitmapFactory.Options options=new BitmapFactory.Options();options.inSampleSize=4;image=BitmapFactory.decodeStream(in,null,options);
            }catch(Exception ignored){}
            Bitmap loaded=image;view.post(()->{if(path.equals(view.getTag())&&loaded!=null)view.setImageBitmap(loaded);});
        });
    }

    public static void open(Context c,String path){
        new androidx.appcompat.app.AlertDialog.Builder(c).setTitle("Ảnh đánh giá").setItems(new String[]{"Xem ảnh","Chia sẻ ảnh","Lưu vào thư viện"},(dialog,which)->{
            if(which==0)view(c,path);else if(which==1){
                try{Uri uri=Uri.parse(path);if("file".equals(uri.getScheme()))uri=androidx.core.content.FileProvider.getUriForFile(c,c.getPackageName()+".files",new File(uri.getPath()));
                    c.startActivity(android.content.Intent.createChooser(new android.content.Intent(android.content.Intent.ACTION_SEND).setType("image/jpeg").putExtra(android.content.Intent.EXTRA_STREAM,uri).addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION),"Chia sẻ ảnh"));
                }catch(Exception e){android.widget.Toast.makeText(c,"Chưa chia sẻ được ảnh",android.widget.Toast.LENGTH_LONG).show();}
            }else saveToGallery(c,path);
        }).show();
    }
    public static void saveToGallery(Context c,String path){
        if(android.os.Build.VERSION.SDK_INT<29){android.widget.Toast.makeText(c,"Dùng Chia sẻ ảnh để lưu bằng ứng dụng thư viện trên thiết bị này",android.widget.Toast.LENGTH_LONG).show();return;}
        com.example.projectcuoikiltdd.data.database.AppDatabase.databaseWriteExecutor.execute(()->{
            Uri saved=null;String message;
            try{
                android.content.ContentValues values=new android.content.ContentValues();
                values.put(android.provider.MediaStore.Images.Media.DISPLAY_NAME,"VietHanh-"+System.currentTimeMillis()+".jpg");
                values.put(android.provider.MediaStore.Images.Media.MIME_TYPE,"image/jpeg");
                values.put(android.provider.MediaStore.Images.Media.RELATIVE_PATH,"Pictures/VietHanh");
                values.put(android.provider.MediaStore.Images.Media.IS_PENDING,1);
                saved=c.getContentResolver().insert(android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI,values);
                if(saved==null)throw new IOException();
                try(InputStream in=c.getContentResolver().openInputStream(Uri.parse(path));OutputStream out=c.getContentResolver().openOutputStream(saved)){
                    if(in==null||out==null)throw new IOException();byte[] b=new byte[8192];int n;while((n=in.read(b))!=-1)out.write(b,0,n);
                }
                values.clear();values.put(android.provider.MediaStore.Images.Media.IS_PENDING,0);c.getContentResolver().update(saved,values,null,null);message="Đã lưu vào Pictures/VietHanh";
            }catch(Exception e){if(saved!=null)c.getContentResolver().delete(saved,null,null);message="Chưa lưu được ảnh vào thư viện";}
            String result=message;new android.os.Handler(android.os.Looper.getMainLooper()).post(()->android.widget.Toast.makeText(c,result,android.widget.Toast.LENGTH_LONG).show());
        });
    }
    public static void view(Context c,String path){
        Uri uri=Uri.parse(path);
        try{
            if("file".equals(uri.getScheme()))uri=androidx.core.content.FileProvider.getUriForFile(c,c.getPackageName()+".files",new File(uri.getPath()));
            c.startActivity(new android.content.Intent(android.content.Intent.ACTION_VIEW).setDataAndType(uri,"image/*").addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION));
        }catch(Exception e){android.widget.Toast.makeText(c,"Chưa có ứng dụng xem ảnh",android.widget.Toast.LENGTH_SHORT).show();}
    }
}
