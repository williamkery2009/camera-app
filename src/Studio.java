package in.kery.gate;

import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.hardware.camera2.*;
import android.hardware.camera2.params.*;
import android.media.*;
import android.net.Uri;
import android.os.*;
import android.provider.MediaStore;
import android.util.*;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.util.*;
import java.util.function.*;
import static android.hardware.camera2.CameraCharacteristics.*;
import static android.Manifest.permission.*;

public class Studio extends Activity implements TextureView.SurfaceTextureListener {
    static final int LIME=0xffd4fa80, INK=0xff0c0f12, PAPER=0xfff1f4f5, RED=0xffff5149;
    final HandlerThread thread=new HandlerThread("Gate camera");
    Handler work;
    CameraManager manager;
    SharedPreferences prefs;
    TextureView texture;
    FrameLayout stage;
    Guides guides;
    TextView info,detail,fire,mode,lens,clock,settings;
    OrientationEventListener sensor;
    volatile int rotation;
    volatile boolean active;
    Uri latest;
    int dp(int x){return Math.round(getResources().getDisplayMetrics().density*x);}
    TextView label(String text,int sp,int color){
        TextView v=new TextView(this);
        v.setText(text); v.setTextSize(sp); v.setTextColor(color);
        v.setGravity(Gravity.CENTER); v.setTypeface(Typeface.DEFAULT_BOLD);
        v.setLetterSpacing(.065f);v.setPadding(dp(3),0,dp(3),0);
        return v;
    }
    LinearLayout row(LinearLayout parent,int height,View... children){
        LinearLayout line=new LinearLayout(this);
        line.setGravity(Gravity.CENTER);
        for(View v:children)line.addView(v,new LinearLayout.LayoutParams(0,-1,1));
        parent.addView(line,-1,dp(height));return line;
    }
    class Guides extends View {
        Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
        Guides(){super(Studio.this);}
        protected void onDraw(Canvas c){
            int w=getWidth(),h=getHeight();
            p.setColor(0x75ffffff);p.setStrokeWidth(dp(1));
            if(flag("Grid",true))for(int i=1;i<3;i++){
                c.drawLine(i*w/3f,0,i*w/3f,h,p); c.drawLine(0,i*h/3f,w,i*h/3f,p);
            }
            int guide=num("Frame guide",0);
            if(guide!=0){
                float ratio=guide==1?1:guide==2?16/9f:2.39f;
                float dx=Math.max(0,(w-h/ratio)/2),dy=Math.max(0,(h-w*ratio)/2);
                p.setColor(0x99000000);
                c.drawRect(0,0,dx,h,p);c.drawRect(w-dx,0,w,h,p);
                c.drawRect(0,0,w,dy,p);c.drawRect(0,h-dy,w,h,p);
            }
        }
    }
    protected void onCreate(Bundle b){
        super.onCreate(b);
        thread.start();work=new Handler(thread.getLooper());
        prefs=getSharedPreferences("controls",0);
        manager=getSystemService(CameraManager.class);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        LinearLayout root=new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);root.setBackgroundColor(INK);
        root.setOnApplyWindowInsetsListener((v,in)->{
            v.setPadding(dp(6),in.getSystemWindowInsetTop(),dp(6),in.getSystemWindowInsetBottom());return in;
        });
        settings=label("CONTROLS",11,PAPER);clock=label("READY",12,LIME);
        row(root,50,label("GATE / 21",15,LIME),clock,settings);
        info=label("Connecting camera…",13,PAPER);root.addView(info,-1,dp(36));
        stage=new FrameLayout(this);texture=new TextureView(this);guides=new Guides();
        stage.addView(texture);stage.addView(guides);
        root.addView(stage,new LinearLayout.LayoutParams(-1,0,1));
        detail=label("",11,LIME);root.addView(detail,-1,dp(40));
        mode=label("VIDEO",13,PAPER);lens=label("LENS",12,PAPER);
        fire=label("",12,INK);fire.setContentDescription("Shutter");
        FrameLayout holder=new FrameLayout(this);
        holder.addView(fire,new FrameLayout.LayoutParams(dp(74),dp(74),Gravity.CENTER));
        row(root,94,mode,holder,lens);
        TextView last=label("LAST SHOT",11,PAPER),report=label("CAMERA INFO",11,PAPER);
        row(root,48,last,report);
        setContentView(root);
        texture.setSurfaceTextureListener(this);
        fire.setOnClickListener(v->{if(!granted(CAMERA))permissions();else work.post(this::shutter);});
        settings.setOnClickListener(v->work.post(()->{if(ready&&!recording&&!busy)controls();}));
        mode.setOnClickListener(v->work.post(()->{if(!busy&&!recording&&device!=null){video=!video;fallback=false;configure(false);}}));
        lens.setOnClickListener(v->work.post(()->{if(!busy&&!recording&&ids!=null&&ids.length>0){index=(index+1)%ids.length;connect();}}));
        report.setOnClickListener(v->work.post(this::report));
        last.setOnClickListener(v->{
            if(latest==null){note("No captures this session");return;}
            try{startActivity(new Intent(Intent.ACTION_VIEW,latest).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION));}
            catch(Exception e){note("Open DCIM/Gate21 in Gallery");}
        });
        sensor=new OrientationEventListener(this){
            public void onOrientationChanged(int angle){
                if(angle>=0&&Math.abs((angle-rotation+540)%360-180)>55)rotation=((angle+45)/90*90)%360;
            }
        };
        if(!granted(CAMERA))permissions();
    }
    boolean granted(String p){return checkSelfPermission(p)==PackageManager.PERMISSION_GRANTED;}
    void permissions(){requestPermissions(new String[]{CAMERA,RECORD_AUDIO},4);}
    public void onRequestPermissionsResult(int code,String[] p,int[] r){
        super.onRequestPermissionsResult(code,p,r);
        if(granted(CAMERA))launch();else info.setText("Tap shutter to grant camera access");
    }
    protected void onResume(){super.onResume();active=true;sensor.enable();launch();}
    void launch(){if(active&&texture.isAvailable()&&granted(CAMERA))work.post(()->{if(device==null&&!opening)connect();});}
    protected void onPause(){active=false;sensor.disable();work.post(this::disconnect);super.onPause();}
    protected void onDestroy(){work.post(thread::quitSafely);super.onDestroy();}
    public void onSurfaceTextureAvailable(SurfaceTexture t,int w,int h){launch();}
    public boolean onSurfaceTextureDestroyed(SurfaceTexture t){work.post(()->{disconnect();t.release();});return false;}
    public void onSurfaceTextureUpdated(SurfaceTexture t){}
    public void onSurfaceTextureSizeChanged(SurfaceTexture t,int w,int h){}
    void note(String msg){runOnUiThread(()->Toast.makeText(this,msg,Toast.LENGTH_SHORT).show());}
    String[] ids;
    int index,epoch,generation;
    boolean opening,ready,recording,busy,video=true,front;
    CameraCharacteristics caps;
    StreamConfigurationMap map;
    CameraDevice device;
    CameraCaptureSession session;
    Surface preview,videoTarget,encoder;
    ImageReader reader;
    Size size,viewSize;
    MediaRecorder recorder;
    LogPipe pipe;
    Uri pending;
    ParcelFileDescriptor fd;
    long began;
    int num(String k,int def){return prefs.getInt(k,def);}
    boolean flag(String k,boolean def){return num(k,def?1:0)!=0;}
    String key(String k){return ids[index]+"/"+k;}
    int val(String k,int def){return num(key(k),def);}
    boolean has(int[] list,int x){if(list!=null)for(int y:list)if(x==y)return true;return false;}
    boolean raw(){return !video&&val("DNG",0)==1&&has(caps.get(REQUEST_AVAILABLE_CAPABILITIES),REQUEST_AVAILABLE_CAPABILITIES_RAW);}
    boolean log(){return flag("Software Log",false);}
    boolean hevc(){return flag("HEVC",false);}
    int angle(){return (caps.get(SENSOR_ORIENTATION)+(front?-rotation:rotation)+360)%360;}
    void connect(){
        disconnect();
        if(!active)return;
        try{
            if(ids==null){
                ids=manager.getCameraIdList();
                for(int i=0;i<ids.length;i++)if(manager.getCameraCharacteristics(ids[i]).get(LENS_FACING)==LENS_FACING_BACK){index=i;break;}
            }
            caps=manager.getCameraCharacteristics(ids[index]);
            front=caps.get(LENS_FACING)==LENS_FACING_FRONT;
            map=caps.get(SCALER_STREAM_CONFIGURATION_MAP);
            opening=true;int token=epoch;
            manager.openCamera(ids[index],new CameraDevice.StateCallback(){
                public void onOpened(CameraDevice d){
                    if(token!=epoch||!active){d.close();return;}
                    opening=false;device=d;configure(false);
                }
                public void onDisconnected(CameraDevice d){onError(d,0);}
                public void onError(CameraDevice d,int e){
                    if(token==epoch){disconnect();note("Camera unavailable ("+e+"). Tap Lens to retry.");}
                    d.close();
                }
            },work);
        }catch(Exception e){opening=false;note("Cannot open camera: "+e.getMessage());}
    }
    static long area(Size s){return (long)s.getWidth()*s.getHeight();}
    static double ratio(Size s){return (double)s.getWidth()/s.getHeight();}
    static void add(List<Size> list,Size[] sizes){if(sizes!=null)for(Size s:sizes)if(!list.contains(s))list.add(s);}
    List<Size> sizes(){
        List<Size> list=new ArrayList<>();
        if(video){
            add(list,map.getOutputSizes(MediaRecorder.class));
            if(log())list.retainAll(Arrays.asList(map.getOutputSizes(SurfaceTexture.class)));
            MediaCodecInfo.VideoCapabilities vc=codec();
            list.removeIf(s->vc!=null&&!vc.isSizeSupported(s.getWidth(),s.getHeight()));
        }else{
            int format=raw()?ImageFormat.RAW_SENSOR:ImageFormat.JPEG;
            add(list,map.getOutputSizes(format));add(list,map.getHighResolutionOutputSizes(format));
        }
        list.sort((a,b)->Long.compare(area(b),area(a)));return list;
    }
    MediaCodecInfo.VideoCapabilities codec(){
        String mime=hevc()?"video/hevc":"video/avc";
        MediaCodecInfo.VideoCapabilities other=null;
        for(MediaCodecInfo c:new MediaCodecList(MediaCodecList.REGULAR_CODECS).getCodecInfos()){
            if(!c.isEncoder())continue;
            try{other=c.getCapabilitiesForType(mime).getVideoCapabilities();if(c.isHardwareAccelerated())return other;}
            catch(IllegalArgumentException ignored){}
        }
        return other;
    }
    String resolutionKey(){return key(video?(log()?"Log size":"Video size"):(raw()?"Raw size":"Photo size"));}
    Size choose(List<Size> list){
        String selected=prefs.getString(resolutionKey(),"max");
        double sensorRatio=(double)caps.get(SENSOR_INFO_ACTIVE_ARRAY_SIZE).width()/caps.get(SENSOR_INFO_ACTIVE_ARRAY_SIZE).height();
        for(Size s:list)if(s.toString().equals(selected)||("gate".equals(selected)&&Math.abs(ratio(s)-sensorRatio)<.025))return s;
        return list.get(0);
    }
    Size previewSize(){
        List<Size> list=new ArrayList<>();add(list,map.getOutputSizes(SurfaceTexture.class));
        list.sort(Comparator.comparingDouble(s->(area(s)>2073600?10:0)+Math.abs(ratio(s)-ratio(size))*100-area(s)/3000000.));
        return list.get(0);
    }
    void layout(){
        double r=viewSize==null?1:ratio(viewSize);
        if(caps.get(SENSOR_ORIENTATION)%180!=0)r=1/r;
        final double a=r;
        runOnUiThread(()->{
            int w=stage.getWidth(),h=stage.getHeight();
            if(w>a*h)w=(int)(a*h);else h=(int)(w/a);
            for(View v:new View[]{texture,guides})v.setLayoutParams(new FrameLayout.LayoutParams(w,h,Gravity.CENTER));
            guides.invalidate();
        });
    }
    Range<Integer> fpsRange(){
        Range<Integer>[] choices=caps.get(CONTROL_AE_AVAILABLE_TARGET_FPS_RANGES);
        int goal=val("FPS",30);
        long ns=log()?map.getOutputMinFrameDuration(SurfaceTexture.class,size):map.getOutputMinFrameDuration(MediaRecorder.class,size);
        if(ns>0)goal=Math.min(goal,(int)Math.round(1e9/ns));
        final int wanted=goal;
        return Collections.min(Arrays.asList(choices),Comparator.comparingInt(r->
            Math.abs(r.getUpper()-wanted)*100+r.getUpper()-r.getLower()));
    }
    int bitrate(){
        int mb=num("Mbps",0);
        int b=mb>0?mb*1000000:(int)Math.min(160000000,Math.max(5000000,area(size)*fpsRange().getUpper()*.6));
        MediaCodecInfo.VideoCapabilities vc=codec();
        return vc==null?b:vc.getBitrateRange().clamp(b);
    }
    void tune(CaptureRequest.Builder b,boolean still){
        int[] af=caps.get(CONTROL_AF_AVAILABLE_MODES);
        int continuous=video?CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_VIDEO:CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE;
        Float min=caps.get(LENS_INFO_MINIMUM_FOCUS_DISTANCE);
        int focus=val("Focus",-1);
        if(focus>=0&&min!=null&&min>0){
            b.set(CaptureRequest.CONTROL_AF_MODE,CaptureRequest.CONTROL_AF_MODE_OFF);
            b.set(CaptureRequest.LENS_FOCUS_DISTANCE,min*focus/100f);
        }else if(has(af,continuous))b.set(CaptureRequest.CONTROL_AF_MODE,continuous);
        int iso=val("ISO",0);
        if(iso>0){
            b.set(CaptureRequest.CONTROL_AE_MODE,CaptureRequest.CONTROL_AE_MODE_OFF);
            b.set(CaptureRequest.SENSOR_SENSITIVITY,iso);
            long t=caps.get(SENSOR_INFO_EXPOSURE_TIME_RANGE).clamp(1000000000L/val("Shutter",60));
            if(video)t=Math.min(t,1000000000L/fpsRange().getUpper());
            else if(!still)t=Math.min(t,100000000L);
            b.set(CaptureRequest.SENSOR_EXPOSURE_TIME,t);
            if(video)b.set(CaptureRequest.SENSOR_FRAME_DURATION,1000000000L/fpsRange().getUpper());
        }else{
            b.set(CaptureRequest.CONTROL_AE_EXPOSURE_COMPENSATION,val("EV",0));
            if(video)b.set(CaptureRequest.CONTROL_AE_TARGET_FPS_RANGE,fpsRange());
        }
        b.set(CaptureRequest.CONTROL_AWB_MODE,val("WB",CaptureRequest.CONTROL_AWB_MODE_AUTO));
        if(val("Torch",0)>0)b.set(CaptureRequest.FLASH_MODE,CaptureRequest.FLASH_MODE_TORCH);
        if(video&&has(caps.get(CONTROL_AVAILABLE_VIDEO_STABILIZATION_MODES),1))
            b.set(CaptureRequest.CONTROL_VIDEO_STABILIZATION_MODE,val("EIS",0));
        Rect a=caps.get(SENSOR_INFO_ACTIVE_ARRAY_SIZE);
        float z=val("Zoom",10)/10f;
        int dx=(int)(a.width()*(1-1/z)/2),dy=(int)(a.height()*(1-1/z)/2);
        b.set(CaptureRequest.SCALER_CROP_REGION,new Rect(a.left+dx,a.top+dy,a.right-dx,a.bottom-dy));
        if(still&&!raw()){
            b.set(CaptureRequest.JPEG_QUALITY,(byte)100);b.set(CaptureRequest.JPEG_ORIENTATION,angle());
            if(has(caps.get(NOISE_REDUCTION_AVAILABLE_NOISE_REDUCTION_MODES),2))b.set(CaptureRequest.NOISE_REDUCTION_MODE,2);
            if(has(caps.get(EDGE_AVAILABLE_EDGE_MODES),2))b.set(CaptureRequest.EDGE_MODE,2);
        }
    }
    boolean fallback;
    void configure(boolean start){
        if(device==null||!active)return;
        clearSession();
        final int token=generation;
        busy=true;
        try{
            if(!start){
                List<Size> options=sizes();
                if(video&&options.isEmpty()){
                    prefs.edit().putInt("HEVC",0).putInt("Software Log",0).apply();
                    note("No matching encoder size. Using Direct AVC.");
                    options=sizes();
                }
                size=choose(options);
                if(fallback&&video)for(Size s:sizes())if(s.getWidth()<=1920&&s.getHeight()<=1080){size=s;break;}
            }
            viewSize=previewSize();layout();
            SurfaceTexture t=texture.getSurfaceTexture();
            if(t==null){busy=false;return;}
            t.setDefaultBufferSize(viewSize.getWidth(),viewSize.getHeight());
            preview=new Surface(t);
            List<Surface> outputs=new ArrayList<>();outputs.add(preview);
            if(!video){
                reader=ImageReader.newInstance(size.getWidth(),size.getHeight(),raw()?ImageFormat.RAW_SENSOR:ImageFormat.JPEG,2);
                reader.setOnImageAvailableListener(r->{
                    if(r!=reader)return;
                    try{
                        Image i=r.acquireNextImage();if(i==null)return;
                        if(!busy||!ready){i.close();return;}
                        shot=i;savePhoto();
                    }catch(Exception e){photoDone("Photo failed");}
                },work);
                outputs.add(reader.getSurface());
            }else if(start){
                prepare(token);outputs.add(videoTarget);
            }
            device.createCaptureSession(outputs,new CameraCaptureSession.StateCallback(){
                public void onConfigured(CameraCaptureSession s){
                    if(token!=generation||!active){s.close();return;}
                    session=s;
                    try{
                        CaptureRequest.Builder b=device.createCaptureRequest(start?CameraDevice.TEMPLATE_RECORD:CameraDevice.TEMPLATE_PREVIEW);
                        b.addTarget(preview);if(start)b.addTarget(videoTarget);
                        tune(b,false);
                        if(start){recorder.start();began=SystemClock.elapsedRealtime();}
                        s.setRepeatingRequest(b.build(),null,work);
                        recording=start;busy=false;ready=true;update();
                        if(start)tick.run();
                    }catch(Exception e){failed(start,e.toString());}
                }
                public void onConfigureFailed(CameraCaptureSession s){
                    s.close();if(token==generation)failed(start,"Unsupported streams");
                }
            },work);
        }catch(Exception e){failed(start,e.toString());}
    }
    void failed(boolean start,String reason){
        Log.e("Gate21",reason);
        if(recording){
            stop();note("Recording interrupted. Check the clip before continuing.");
            if(active)configure(false);
            return;
        }
        clearSession();
        if(start&&!fallback){
            fallback=true;
            prefs.edit().putInt("HEVC",0).putInt("Mbps",0).putInt(key("FPS"),30).apply();
            note("Trying AVC at up to 1080p / 30");retry=true;configure(false);
            return;
        }
        retry=false;
        if(start){note("Recording unavailable. Try Direct or a smaller size.");configure(false);return;}
        if(!fallback){
            fallback=true;
            prefs.edit().putInt(key("DNG"),0).putInt(key("ISO"),0).putInt(key("Focus"),-1)
                .putInt(key("Torch"),0).putInt(key("EIS"),0).putInt(key("Zoom"),10)
                .putInt(key("WB"),1).putInt(key("FPS"),30).putString(key("Photo size"),"max").apply();
            if(!video)for(Size s:sizes())if(area(s)<=13000000){prefs.edit().putString(resolutionKey(),s.toString()).apply();break;}
            note("Retrying with compatible settings");configure(false);
        }else{busy=false;note("Preview failed. Switch lens or mode.");}
    }
    boolean retry;
    void update(){
        boolean rec=recording,vid=video;
        String line=(front?"Front ":"Rear ")+ids[index]+"    "+size+"    "+(video?fpsRange().getUpper()+" fps target":raw()?"RAW DNG":"JPEG 100");
        String meta=video?(log()?"SW LOG":"DIRECT")+"   "+(hevc()?"HEVC":"AVC")+"   "+bitrate()/1000000+" Mb/s"+(audio()?"   MIC":"   MUTE"):"ISO "+(val("ISO",0)==0?"AUTO":val("ISO",0))+"   "+String.format(Locale.US,"%.1f MP",area(size)/1e6);
        final String description=meta+(Math.abs(ratio(viewSize)-ratio(size))>.03?"   ≈ preview":"");
        runOnUiThread(()->{
            info.setText(line);detail.setText(description);
            mode.setText(vid?"VIDEO ⇄":"PHOTO ⇄");
            clock.setTextColor(rec?RED:LIME);clock.setText(rec?"● 00:00":"READY");
            GradientDrawable d=new GradientDrawable();d.setColor(vid?RED:PAPER);
            d.setCornerRadius(dp(rec?14:40));d.setStroke(dp(4),PAPER);fire.setBackground(d);
            fire.setText(rec?"STOP":"");settings.setAlpha(rec?.4f:1);mode.setAlpha(rec?.4f:1);lens.setAlpha(rec?.4f:1);
        });
        if(retry&&!recording){retry=false;configure(true);}
    }
    Runnable tick=new Runnable(){
        public void run(){
            if(!recording)return;
            long sec=(SystemClock.elapsedRealtime()-began)/1000;
            String text=String.format(Locale.US,"● %02d:%02d",sec/60,sec%60);
            runOnUiThread(()->clock.setText(text));work.postDelayed(this,500);
        }
    };
    boolean audio(){return granted(RECORD_AUDIO)&&flag("Microphone",true);}
    Uri create(String ext,String mime)throws IOException{
        ContentValues v=new ContentValues();
        v.put(MediaStore.MediaColumns.DISPLAY_NAME,"G21_"+System.currentTimeMillis()+"."+ext);
        v.put("mime_type",mime);v.put("relative_path","DCIM/Gate21");v.put("is_pending",1);
        Uri u=getContentResolver().insert(video?MediaStore.Video.Media.EXTERNAL_CONTENT_URI:MediaStore.Images.Media.EXTERNAL_CONTENT_URI,v);
        if(u==null)throw new IOException("Storage unavailable");return u;
    }
    void publish(Uri u)throws IOException{
        ContentValues v=new ContentValues();v.put("is_pending",0);
        if(getContentResolver().update(u,v,null,null)!=1)throw new IOException("Publish failed");
        runOnUiThread(()->latest=u);
    }
    void discard(Uri u){if(u!=null)try{getContentResolver().delete(u,null,null);}catch(Exception ignored){}}
    void prepare(int token)throws Exception{
        pending=create("mp4","video/mp4");
        fd=getContentResolver().openFileDescriptor(pending,"rw");
        recorder=new MediaRecorder();
        if(audio())recorder.setAudioSource(MediaRecorder.AudioSource.CAMCORDER);
        recorder.setVideoSource(MediaRecorder.VideoSource.SURFACE);
        recorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4);
        recorder.setVideoSize(size.getWidth(),size.getHeight());
        recorder.setVideoFrameRate(fpsRange().getUpper());
        recorder.setVideoEncodingBitRate(bitrate());
        recorder.setVideoEncoder(hevc()?MediaRecorder.VideoEncoder.HEVC:MediaRecorder.VideoEncoder.H264);
        if(audio()){
            recorder.setAudioEncoder(MediaRecorder.AudioEncoder.AAC);
            recorder.setAudioSamplingRate(48000);recorder.setAudioEncodingBitRate(192000);
        }
        recorder.setOrientationHint(angle());recorder.setOutputFile(fd.getFileDescriptor());
        recorder.setOnErrorListener((r,a,b)->{if(token==generation)failed(true,"Encoder error");});
        recorder.prepare();encoder=recorder.getSurface();videoTarget=encoder;
        if(log()){
            pipe=new LogPipe();
            pipe.open(encoder,size.getWidth(),size.getHeight(),work,()->{
                if(token==generation)failed(true,"Log pipeline failed");
            });videoTarget=pipe.input;
        }
    }
    void stop(){
        recording=false;work.removeCallbacks(tick);
        try{
            if(session!=null)try{session.stopRepeating();}catch(Exception ignored){}
            recorder.stop();publish(pending);pending=null;note("Video saved");
        }catch(Exception e){note("Video could not be saved");}
        clearSession();
    }
    void clearSession(){
        generation++;ready=false;busy=false;recording=false;work.removeCallbacks(tick);
        if(session!=null){session.close();session=null;}
        if(pipe!=null){pipe.close();pipe=null;}
        if(encoder!=null){encoder.release();encoder=null;}
        if(recorder!=null){recorder.release();recorder=null;}
        if(fd!=null){try{fd.close();}catch(IOException ignored){}fd=null;}
        discard(pending);pending=null;
        if(shot!=null){shot.close();shot=null;}result=null;
        if(reader!=null){reader.close();reader=null;}
        if(preview!=null){preview.release();preview=null;}
    }
    void disconnect(){
        epoch++;opening=false;retry=false;fallback=false;
        if(recording)stop();else clearSession();
        if(device!=null){device.close();device=null;}
    }
    Image shot;
    TotalCaptureResult result;
    int shotAngle,serial;
    void shutter(){
        if(busy||!ready||!active)return;
        if(recording){stop();configure(false);return;}
        if(video){configure(true);return;}
        busy=true;int id=++serial,token=generation;
        runOnUiThread(()->clock.setText("SAVING"));
        try{
            shotAngle=angle();
            CaptureRequest.Builder b=device.createCaptureRequest(CameraDevice.TEMPLATE_STILL_CAPTURE);
            tune(b,true);b.addTarget(reader.getSurface());
            session.capture(b.build(),new CameraCaptureSession.CaptureCallback(){
                public void onCaptureCompleted(CameraCaptureSession s,CaptureRequest req,TotalCaptureResult res){
                    if(id==serial&&token==generation&&busy){result=res;savePhoto();}
                }
                public void onCaptureFailed(CameraCaptureSession s,CaptureRequest req,CaptureFailure reason){
                    if(id==serial&&token==generation&&busy)photoDone("Capture failed");
                }
            },work);
            work.postDelayed(()->{if(id==serial&&token==generation&&busy){photoDone("Capture timed out");configure(false);}},12000);
        }catch(Exception e){photoDone("Capture failed");}
    }
    void savePhoto(){
        if(shot==null||result==null)return;
        Uri u=null;
        try{
            u=raw()?create("dng","image/x-adobe-dng"):create("jpg","image/jpeg");
            try(OutputStream out=getContentResolver().openOutputStream(u)){
                if(raw()){
                    try(DngCreator d=new DngCreator(caps,result)){
                        d.setOrientation(new int[]{1,6,3,8}[shotAngle/90]);d.writeImage(out,shot);
                    }
                }else{
                    java.nio.ByteBuffer buf=shot.getPlanes()[0].getBuffer();
                    byte[] bytes=new byte[65536];
                    while(buf.hasRemaining()){int n=Math.min(buf.remaining(),bytes.length);buf.get(bytes,0,n);out.write(bytes,0,n);}
                }
            }
            publish(u);photoDone("Photo saved");
        }catch(Exception e){discard(u);photoDone("Unable to save photo");}
    }
    void photoDone(String msg){
        if(shot!=null)shot.close();shot=null;result=null;busy=false;note(msg);update();
    }
    class Menu {
        ArrayList<String> names=new ArrayList<>();
        ArrayList<Runnable> actions=new ArrayList<>();
        void add(String name,Runnable action){names.add(name);actions.add(action);}
        void show(String title){
            runOnUiThread(()->{
                if(!active||isFinishing())return;
                new AlertDialog.Builder(Studio.this).setTitle(title)
                    .setItems(names.toArray(new String[0]),(d,i)->actions.get(i).run())
                    .setNegativeButton("Close",null).show();
            });
        }
        void option(String title,String k,int def,int[] values,String[] labels){
            Menu sub=new Menu();int current=num(k,def);
            String selected="Auto";
            for(int i=0;i<values.length;i++){
                int x=values[i];String label=labels==null?""+x:labels[i];
                if(x==current)selected=label;
                sub.add((x==current?"✓   ":"      ")+label,()->change(e->e.putInt(k,x)));
            }
            add(title+"    ·    "+selected,()->sub.show(title));
        }
        void toggle(String title,String k,int def){
            boolean enabled=num(k,def)==1;
            add(title+"    ·    "+(enabled?"On":"Off"),()->change(e->e.putInt(k,enabled?0:1)));
        }
    }
    void change(Consumer<SharedPreferences.Editor> edit){
        work.post(()->{
            if(!ready||recording||busy)return;
            SharedPreferences.Editor e=prefs.edit();edit.accept(e);e.apply();
            fallback=false;configure(false);
        });
    }
    void controls(){
        Menu m=new Menu(),res=new Menu();
        String k=resolutionKey();
        res.add("Maximum pixels",()->change(e->e.putString(k,"max")));
        Rect sensorRect=caps.get(SENSOR_INFO_ACTIVE_ARRAY_SIZE);
        double ar=(double)sensorRect.width()/sensorRect.height();
        boolean gate=false;
        for(Size s:sizes()){
            if(!gate&&Math.abs(ratio(s)-ar)<.025){
                gate=true;res.add("Sensor aspect  ·  "+s,()->change(e->e.putString(k,"gate")));
            }
            res.add(s+"    "+String.format(Locale.US,"%.2f : 1",ratio(s)),()->change(e->e.putString(k,s.toString())));
        }
        m.add("Resolution    ·    "+size,()->res.show("Capture size"));
        if(video){
            m.toggle("Software Log (SDR)","Software Log",0);
            m.toggle("HEVC instead of AVC","HEVC",0);
            if(granted(RECORD_AUDIO))m.toggle("Microphone","Microphone",1);
            else m.add("Allow microphone",()->requestPermissions(new String[]{RECORD_AUDIO},5));
            m.option("Bitrate (Mb/s)","Mbps",0,new int[]{0,8,16,24,35,50,75,100},new String[]{"Auto","8","16","24","35","50","75","100"});
            TreeSet<Integer> rates=new TreeSet<>();
            for(Range<Integer> r:caps.get(CONTROL_AE_AVAILABLE_TARGET_FPS_RANGES))rates.add(r.getUpper());
            m.option("Target fps",key("FPS"),30,rates.stream().mapToInt(i->i).toArray(),null);
            if(has(caps.get(CONTROL_AVAILABLE_VIDEO_STABILIZATION_MODES),1))m.toggle("Stabilization",key("EIS"),0);
        }else if(has(caps.get(REQUEST_AVAILABLE_CAPABILITIES),REQUEST_AVAILABLE_CAPABILITIES_RAW))
            m.toggle("RAW DNG",key("DNG"),0);
        if(Boolean.TRUE.equals(caps.get(FLASH_INFO_AVAILABLE)))m.toggle("Torch",key("Torch"),0);
        if(has(caps.get(REQUEST_AVAILABLE_CAPABILITIES),REQUEST_AVAILABLE_CAPABILITIES_MANUAL_SENSOR)){
            Range<Integer> iso=caps.get(SENSOR_INFO_SENSITIVITY_RANGE);
            TreeSet<Integer> isos=new TreeSet<>(Arrays.asList(0,iso.getLower(),iso.getUpper()));
            for(int i:new int[]{50,100,200,400,800,1600,3200,6400})if(iso.contains(i))isos.add(i);
            m.option("ISO",key("ISO"),0,isos.stream().mapToInt(i->i).toArray(),isos.stream().map(i->i==0?"Auto":""+i).toArray(String[]::new));
            if(val("ISO",0)>0){
                int[] times=Arrays.stream(new int[]{1,2,4,8,15,24,30,48,50,60,100,120,250,500,1000,2000,4000})
                    .filter(x->(!video||x>=fpsRange().getUpper())&&caps.get(SENSOR_INFO_EXPOSURE_TIME_RANGE).contains(1000000000L/x)).toArray();
                m.option("Exposure",key("Shutter"),60,times,Arrays.stream(times).mapToObj(i->"1/"+i+" s").toArray(String[]::new));
            }
        }
        Range<Integer> ev=caps.get(CONTROL_AE_COMPENSATION_RANGE);
        if(val("ISO",0)==0&&ev.getUpper()>0){
            int[] steps=java.util.stream.IntStream.rangeClosed(ev.getLower(),ev.getUpper()).toArray();
            m.option("Exposure compensation",key("EV"),0,steps,Arrays.stream(steps).mapToObj(i->String.format(Locale.US,"%+.2f EV",i*caps.get(CONTROL_AE_COMPENSATION_STEP).floatValue())).toArray(String[]::new));
        }
        Float min=caps.get(LENS_INFO_MINIMUM_FOCUS_DISTANCE);
        if(min!=null&&min>0&&has(caps.get(CONTROL_AF_AVAILABLE_MODES),0))
            m.option("Focus",key("Focus"),-1,new int[]{-1,0,5,10,20,35,50,75,100},new String[]{"Auto","Infinity","5%","10%","20%","35%","50%","75%","Nearest"});
        String[] wb={"Off","Auto","Tungsten","Fluorescent","Warm fluorescent","Daylight","Cloudy","Twilight","Shade"};
        int[] awb=Arrays.stream(caps.get(CONTROL_AWB_AVAILABLE_MODES)).filter(i->i>0&&i<wb.length).toArray();
        m.option("White balance",key("WB"),1,awb,Arrays.stream(awb).mapToObj(i->wb[i]).toArray(String[]::new));
        int[] zoom=Arrays.stream(new int[]{10,12,15,20,30,40,50,60,80,100}).filter(i->i<=10*caps.get(SCALER_AVAILABLE_MAX_DIGITAL_ZOOM)).toArray();
        m.option("Digital zoom",key("Zoom"),10,zoom,Arrays.stream(zoom).mapToObj(i->i/10f+"×").toArray(String[]::new));
        m.toggle("Thirds grid","Grid",1);
        m.option("Frame guide","Frame guide",0,new int[]{0,1,2,3},new String[]{"Off","Square","16:9","2.39:1"});
        m.add("Reset all controls",()->change(e->e.clear()));
        m.show(video?"Video controls":"Photo controls");
    }
    void report(){
        if(caps==null||map==null)return;
        String data=Build.MANUFACTURER+" "+Build.MODEL+" / Android "+Build.VERSION.RELEASE+
            "\nLens "+ids[index]+"  •  active array "+caps.get(SENSOR_INFO_ACTIVE_ARRAY_SIZE)+
            "\nRAW: "+has(caps.get(REQUEST_AVAILABLE_CAPABILITIES),REQUEST_AVAILABLE_CAPABILITIES_RAW)+
            "\nManual sensor: "+has(caps.get(REQUEST_AVAILABLE_CAPABILITIES),REQUEST_AVAILABLE_CAPABILITIES_MANUAL_SENSOR)+
            "\nISO: "+caps.get(SENSOR_INFO_SENSITIVITY_RANGE)+"\nAE fps: "+Arrays.toString(caps.get(CONTROL_AE_AVAILABLE_TARGET_FPS_RANGES))+
            "\n\nRecorder\n"+Arrays.toString(map.getOutputSizes(MediaRecorder.class))+
            "\n\nJPEG\n"+Arrays.toString(map.getOutputSizes(ImageFormat.JPEG))+
            "\n\nHigh resolution JPEG\n"+Arrays.toString(map.getHighResolutionOutputSizes(ImageFormat.JPEG))+
            "\n\nSensor aspect matches proportions only. Full sensor readout is unverified. Software Log remaps processed SDR. Preview stays standard.";
        runOnUiThread(()->{if(active)new AlertDialog.Builder(this).setTitle("Camera2 report").setMessage(data)
            .setPositiveButton("Close",null).setNeutralButton("Copy",(d,i)->getSystemService(ClipboardManager.class).setPrimaryClip(ClipData.newPlainText("Camera2",data))).show();});
    }
}
