package com.example.projectcuoikiltdd.utils;
public final class Money {
    private Money(){}
    public static String format(android.content.Context c,double vnd){
        var p=c.getSharedPreferences("preferences",0);
        if("USD".equals(p.getString("currency","VND"))){
            double rate;try{rate=Double.parseDouble(p.getString("usdRate","25000"));}catch(Exception e){rate=25000;}
            if(!Double.isFinite(rate)||rate<=0)rate=25000;
            return String.format(java.util.Locale.US,"≈ US$ %.2f",vnd/rate);
        }
        return java.text.NumberFormat.getNumberInstance(new java.util.Locale("vi","VN")).format(vnd)+"đ";
    }
}
