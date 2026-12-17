package in.kery.gate;

import android.app.*;
import android.content.*;
import android.database.Cursor;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.*;
import android.provider.MediaStore;
import android.util.Size;
import android.util.LruCache;
import android.view.*;
import android.widget.*;
import java.util.*;
import java.util.concurrent.*;

// Scoped-storage query. Android only exposes entries this app may read.
public final class Roll extends Activity {
    final ExecutorService io=Executors.newFixedThreadPool(2);
    final ArrayList<Entry> entries=new ArrayList<>();
    final LruCache<Uri,Bitmap> cache=new LruCache<>(30);
    GridView grid;
    TextView status;
    static class Entry {
        Uri uri;
        String title;
        long time;
        Entry(Uri u,String t,long date){uri=u;title=t;time=date;}
    }
    int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
    TextView text(String s,int color,int sp){
        TextView v=new TextView(this);
        v.setText(s);v.setGravity(Gravity.CENTER);v.setTextSize(sp);v.setTextColor(color);
        v.setTypeface(Typeface.DEFAULT_BOLD);return v;
    }
    protected void onCreate(Bundle b){
        super.onCreate(b);
        LinearLayout body=new LinearLayout(this);body.setBackgroundColor(Studio.INK);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setOnApplyWindowInsetsListener((v,in)->{
            v.setPadding(dp(8),in.getSystemWindowInsetTop(),dp(8),in.getSystemWindowInsetBottom());return in;
        });
        LinearLayout bar=new LinearLayout(this);
        TextView back=text("‹  Camera",Studio.LIME,15);back.setOnClickListener(v->finish());
        bar.addView(back,dp(96),-1);
        status=text("Loading…",Studio.PAPER,14);
        bar.addView(status,new LinearLayout.LayoutParams(0,-1,1));body.addView(bar,-1,dp(60));
        grid=new GridView(this);grid.setNumColumns(3);grid.setHorizontalSpacing(dp(4));grid.setVerticalSpacing(dp(4));
        body.addView(grid,-1,-1);setContentView(body);
        grid.setOnItemClickListener((p,v,i,id)->{
            Entry e=entries.get(i);
            try{startActivity(new Intent(Intent.ACTION_VIEW,e.uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION));}
            catch(Exception ex){Toast.makeText(this,"No compatible viewer installed",Toast.LENGTH_SHORT).show();}
        });
        io.execute(()->{
            ArrayList<Entry> list=new ArrayList<>();
            try{
                read(MediaStore.Images.Media.EXTERNAL_CONTENT_URI,false,list);
                read(MediaStore.Video.Media.EXTERNAL_CONTENT_URI,true,list);
            }catch(Exception ex){runOnUiThread(()->status.setText("Open DCIM/Gate21 in Gallery"));return;}
            list.sort((a,c)->Long.compare(c.time,a.time));
            runOnUiThread(()->{
                if(isDestroyed())return;
                entries.addAll(list);status.setText(list.isEmpty()?"No captures yet":"Camera roll   /   "+entries.size());
                grid.setAdapter(new Tiles());
            });
        });
    }
    void read(Uri base,boolean video,List<Entry> data){
        String[] columns={"_id","date_added","width","height","mime_type"};
        try(Cursor c=getContentResolver().query(base,columns,"relative_path = ? AND is_pending = 0",new String[]{"DCIM/Gate21/"},null)){
            if(c==null)return;
            while(c.moveToNext()){
                String kind=video?"▶  ":"image/x-adobe-dng".equals(c.getString(4))?"RAW  ":"";
                data.add(new Entry(ContentUris.withAppendedId(base,c.getLong(0)),kind+c.getInt(2)+" × "+c.getInt(3),c.getLong(1)));
            }
        }
    }
    class Tiles extends BaseAdapter {
        public int getCount(){return entries.size();}
        public Entry getItem(int i){return entries.get(i);}
        public long getItemId(int i){return i;}
        public View getView(int i,View recycled,ViewGroup parent){
            Entry entry=getItem(i);
            FrameLayout box=(FrameLayout)recycled;
            if(box==null){
                box=new FrameLayout(Roll.this);box.setBackgroundColor(0xff22262c);
                box.setLayoutParams(new AbsListView.LayoutParams(-1,Math.max(dp(100),grid.getColumnWidth())));
                ImageView img=new ImageView(Roll.this);img.setScaleType(ImageView.ScaleType.CENTER_CROP);
                box.addView(img,-1,-1);
                TextView caption=text("",Studio.PAPER,10);
                caption.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,new int[]{0,0xc0000000}));
                box.addView(caption,new FrameLayout.LayoutParams(-1,dp(30),Gravity.BOTTOM));
            }
            ((TextView)box.getChildAt(1)).setText(entry.title);
            ImageView target=(ImageView)box.getChildAt(0);target.setTag(entry.uri);
            Bitmap cached=cache.get(entry.uri);target.setImageBitmap(cached);
            if(cached==null&&!io.isShutdown())io.execute(()->{
                try{
                    Bitmap bm=getContentResolver().loadThumbnail(entry.uri,new Size(300,300),null);
                    cache.put(entry.uri,bm);
                    runOnUiThread(()->{if(entry.uri.equals(target.getTag()))target.setImageBitmap(bm);});
                }catch(Exception ignored){}
            });
            return box;
        }
    }
    protected void onDestroy(){io.shutdownNow();cache.evictAll();super.onDestroy();}
}
