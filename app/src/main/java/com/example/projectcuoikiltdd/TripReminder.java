package com.example.projectcuoikiltdd;
import android.app.*;
import android.app.job.*;
import android.content.*;
import com.example.projectcuoikiltdd.activity.LichTrinhActivity;
import com.example.projectcuoikiltdd.data.database.AppDatabase;
public class TripReminder extends JobService {
    public static void schedule(Context c,boolean enabled){
        JobScheduler scheduler=(JobScheduler)c.getSystemService(JOB_SCHEDULER_SERVICE);
        if(!enabled){scheduler.cancel(301);return;}
        scheduler.schedule(new JobInfo.Builder(301,new ComponentName(c,TripReminder.class)).setPeriodic(6*60*60*1000L).setPersisted(false).build());
    }
    @Override public boolean onStartJob(JobParameters p){
        AppDatabase.databaseWriteExecutor.execute(()->{
            try{
                if(!getSharedPreferences("preferences",MODE_PRIVATE).getBoolean("reminders",false))return;
                int owner=com.example.projectcuoikiltdd.utils.UserSession.getInstance(this).getCurrentUserId(this);
                NotificationManager manager=(NotificationManager)getSystemService(NOTIFICATION_SERVICE);
                if(android.os.Build.VERSION.SDK_INT>=26)manager.createNotificationChannel(new NotificationChannel("trips","Nhắc chuyến đi",NotificationManager.IMPORTANCE_DEFAULT));
                long now=System.currentTimeMillis();
                for(var trip:AppDatabase.getDatabase(this).chuyenDiDao().getOwnerNow(owner)){
                    String key="reminded_"+owner+"_"+trip.getIdChuyenDi()+"_"+trip.getNgayBatDau();
                    if(trip.getNgayBatDau()<now||trip.getNgayBatDau()>now+86400000L||getSharedPreferences("preferences",0).getBoolean(key,false))continue;
                    Intent intent=new Intent(this,LichTrinhActivity.class);
                    Notification.Builder b=android.os.Build.VERSION.SDK_INT>=26?new Notification.Builder(this,"trips"):new Notification.Builder(this);
                    manager.notify(trip.getIdChuyenDi(),b.setSmallIcon(android.R.drawable.ic_menu_today).setContentTitle("Chuyến đi sắp bắt đầu").setContentText(trip.getTenChuyenDi()).setAutoCancel(true).setContentIntent(PendingIntent.getActivity(this,trip.getIdChuyenDi(),intent,PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT)).build());
                    getSharedPreferences("preferences",0).edit().putBoolean(key,true).apply();
                }
            }catch(SecurityException ignored){}finally{jobFinished(p,false);}
        });return true;
    }
    @Override public boolean onStopJob(JobParameters p){return true;}
}
