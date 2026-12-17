package in.kery.gate;

import android.content.Context;
import android.graphics.Bitmap;
import java.io.*;
import java.util.Locale;

final class Looks {
    static final String[] names={"Clean","Amber","Coast","Portra","Chrome","Jade","Silver","Dusk","Log"};
    static final int LOG=8;
    private static final byte[][] tables=new byte[names.length][];
    static synchronized byte[] data(Context ctx,int index) throws IOException {
        if(tables[index]==null){
            byte[] raw=new byte[33*33*33*3];
            try(DataInputStream in=new DataInputStream(ctx.getAssets().open("looks/"+names[index].toLowerCase(Locale.ROOT)+".rgb"))){
                in.readFully(raw);
            }
            tables[index]=raw;
        }
        return tables[index];
    }
    private static float lerp(float a,float b,float f){return a+(b-a)*f;}
    private static float slice(byte[] t,int i,float x,float y){
        int j=i+3267;
        return lerp(lerp(t[i]&255,t[i+3]&255,x),lerp(t[j]&255,t[j+3]&255,x),y);
    }
    static void apply(Bitmap image,byte[] lut,float mix){
        int[] row=new int[image.getWidth()];
        for(int line=0;line<image.getHeight();line++){
            image.getPixels(row,0,row.length,0,line,row.length,1);
            for(int p=0;p<row.length;p++){
                int rgb=row[p],out=0xff000000;
                float r=((rgb>>16)&255)*32f/255,g=((rgb>>8)&255)*32f/255,b=(rgb&255)*32f/255;
                int x=Math.min(31,(int)r),y=Math.min(31,(int)g),z=Math.min(31,(int)b);
                int i=3*(x+33*z+1089*y);
                for(int c=0;c<3;c++){
                    float v=lerp(slice(lut,i+c,r-x,g-y),slice(lut,i+c+99,r-x,g-y),b-z);
                    int shift=16-c*8;
                    out|=Math.round(lerp((rgb>>shift)&255,v,mix))<<shift;
                }
                row[p]=out;
            }
            image.setPixels(row,0,row.length,0,line,row.length,1);
        }
    }
}
