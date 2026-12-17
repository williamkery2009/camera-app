package in.kery.gate;

import android.graphics.SurfaceTexture;
import android.view.Surface;
import android.os.Handler;
import android.opengl.*;
import static android.opengl.EGL14.*;
import static android.opengl.GLES20.*;
import java.nio.*;

// Own all GL operations on the camera handler thread. Each target owns its EGL context.
final class LogPipe {
    private EGLDisplay display;
    private EGLSurface output;
    private EGLContext context;
    private SurfaceTexture stream;
    Surface input;
    private final float[] transform=new float[16];
    private int program, matrix;
    private long previous=-1;
    private FloatBuffer vertices;
    private static void check(boolean ok) {
        if(!ok) throw new IllegalStateException("GPU grading unavailable");
    }
    private static int shader(int type, String code) {
        int id=glCreateShader(type);
        glShaderSource(id,code);
        glCompileShader(id);
        int[] ok=new int[1];
        glGetShaderiv(id,GL_COMPILE_STATUS,ok,0);
        check(ok[0]!=0);
        return id;
    }
    void open(Surface sink,int width,int height, Handler worker, Runnable error, android.content.Context ctx,
              int look,float mix,int rotation,boolean mirror,boolean preview) throws java.io.IOException {
        display=eglGetDisplay(EGL_DEFAULT_DISPLAY);
        check(eglInitialize(display,new int[2],0,new int[2],0));
        EGLConfig[] config=new EGLConfig[1];
        int[] attrs={EGL_RENDERABLE_TYPE,EGL_OPENGL_ES2_BIT,EGL_SURFACE_TYPE,EGL_WINDOW_BIT,
                     EGL_RED_SIZE,8,EGL_GREEN_SIZE,8,EGL_BLUE_SIZE,8,0x3142,1,EGL_NONE};
        check(eglChooseConfig(display,attrs,0,config,0,1,new int[1],0)&&config[0]!=null);
        context=eglCreateContext(display,config[0],EGL_NO_CONTEXT,new int[]{EGL_CONTEXT_CLIENT_VERSION,2,EGL_NONE},0);
        output=eglCreateWindowSurface(display,config[0],sink,new int[]{EGL_NONE},0);
        check(eglMakeCurrent(display,output,output,context));
        program=glCreateProgram();
        glAttachShader(program,shader(GL_VERTEX_SHADER,
            "attribute vec4 pos; uniform mat4 tx; varying vec2 uv; void main(){gl_Position=pos;uv=(tx*vec4(pos.xy*.5+.5,0.,1.)).xy;}"));
        try(java.io.InputStream in=ctx.getAssets().open("grade.frag");
            java.util.Scanner sc=new java.util.Scanner(in,"UTF-8")){
            glAttachShader(program,shader(GL_FRAGMENT_SHADER,sc.useDelimiter("\\A").next()));
        }
        glLinkProgram(program);
        int[] id=new int[1];
        glGetProgramiv(program,GL_LINK_STATUS,id,0);
        check(id[0]!=0);
        glUseProgram(program);
        matrix=glGetUniformLocation(program,"tx");
        vertices=ByteBuffer.allocateDirect(32).order(ByteOrder.nativeOrder()).asFloatBuffer();
        vertices.put(new float[]{-1,-1,1,-1,-1,1,1,1}).rewind();
        int pos=glGetAttribLocation(program,"pos");
        glEnableVertexAttribArray(pos);
        glVertexAttribPointer(pos,2,GL_FLOAT,false,0,vertices);
        boolean swap=rotation%180!=0;
        glViewport(0,0,swap?height:width,swap?width:height);
        glActiveTexture(GL_TEXTURE1);
        glGenTextures(1,id,0);
        glBindTexture(GL_TEXTURE_2D,id[0]);
        glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MIN_FILTER,GL_LINEAR);
        glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MAG_FILTER,GL_LINEAR);
        glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_WRAP_S,GL_CLAMP_TO_EDGE);
        glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_WRAP_T,GL_CLAMP_TO_EDGE);
        glPixelStorei(GL_UNPACK_ALIGNMENT,1);
        byte[] bytes=Looks.data(ctx,look);
        ByteBuffer pixels=ByteBuffer.allocateDirect(bytes.length);
        pixels.put(bytes).rewind();
        glTexImage2D(GL_TEXTURE_2D,0,GL_RGB,1089,33,0,GL_RGB,GL_UNSIGNED_BYTE,pixels);
        glUniform1i(glGetUniformLocation(program,"lut"),1);
        glUniform1f(glGetUniformLocation(program,"strength"),mix);
        glActiveTexture(GL_TEXTURE0);
        glUniform1i(glGetUniformLocation(program,"cam"),0);
        float[] orientation=new float[16],combined=new float[16];
        Matrix.setIdentityM(orientation,0);
        Matrix.translateM(orientation,0,.5f,.5f,0);
        Matrix.rotateM(orientation,0,rotation,0,0,1);
        if(mirror)Matrix.scaleM(orientation,0,-1,1,1);
        Matrix.translateM(orientation,0,-.5f,-.5f,0);
        glGenTextures(1,id,0);
        int target=GLES11Ext.GL_TEXTURE_EXTERNAL_OES;
        glBindTexture(target,id[0]);
        glTexParameteri(target,GL_TEXTURE_MIN_FILTER,GL_LINEAR);
        glTexParameteri(target,GL_TEXTURE_MAG_FILTER,GL_LINEAR);
        stream=new SurfaceTexture(id[0]);
        stream.setDefaultBufferSize(width,height);
        input=new Surface(stream);
        int[] dimensions=new int[2];
        stream.setOnFrameAvailableListener(s->{
            if(stream!=s)return;
            try {
                check(eglMakeCurrent(display,output,output,context));
                s.updateTexImage();
                long t=s.getTimestamp();
                if(t<=previous)return;
                previous=t;
                
                s.getTransformMatrix(transform);
                Matrix.multiplyMM(combined,0,transform,0,orientation,0);
                glUniformMatrix4fv(matrix,1,false,combined,0);
                if(preview){
                    check(eglQuerySurface(display,output,EGL_WIDTH,dimensions,0));
                    check(eglQuerySurface(display,output,EGL_HEIGHT,dimensions,1));
                    glViewport(0,0,dimensions[0],dimensions[1]);
                }
                glDrawArrays(GL_TRIANGLE_STRIP,0,4);
                check(glGetError()==GL_NO_ERROR);
                if(!preview)check(EGLExt.eglPresentationTimeANDROID(display,output,t));
                check(eglSwapBuffers(display,output));
            } catch(RuntimeException e){error.run();}
        },worker);
    }
    void close(){
        if(input!=null)input.release();
        if(stream!=null){stream.release();stream=null;}
        if(display!=null){
            eglMakeCurrent(display,EGL_NO_SURFACE,EGL_NO_SURFACE,EGL_NO_CONTEXT);
            if(output!=null)eglDestroySurface(display,output);
            if(context!=null)eglDestroyContext(display,context);
            eglTerminate(display);
        }
    }
}
