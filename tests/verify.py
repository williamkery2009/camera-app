"""Headless Mesa GLES shader check and archive validation, run from project root."""
import ctypes as c, os, zipfile
from pathlib import Path
os.environ['EGL_PLATFORM']='surfaceless'
E,G=c.CDLL('libEGL.so.1'),c.CDLL('libGLESv2.so.2')
P,I=c.c_void_p,c.c_int
def fn(lib,name,t,*args):
    f=getattr(lib,name);f.restype=t;f.argtypes=list(args);return f
d=fn(E,'eglGetDisplay',P,P)(None)
assert fn(E,'eglInitialize',I,P,P,P)(d,None,None)
cfg=P();num=I()
assert fn(E,'eglChooseConfig',I,P,P,P,I,P)(d,(I*11)(0x3040,4,0x3033,1,0x3024,8,0x3023,8,0x3022,8,0x3038),c.byref(cfg),1,c.byref(num)) and num.value
ctx=fn(E,'eglCreateContext',P,P,P,P,P)(d,cfg,None,(I*3)(0x3098,2,0x3038))
assert fn(E,'eglMakeCurrent',I,P,P,P,P)(d,None,None,ctx)
pr=G.glCreateProgram()
vertex=Path('src/LogPipe.java').read_text().split('"attribute vec4 ')[1].split('"')[0]
for kind,code in [(0x8B31,('attribute vec4 '+vertex).encode()),(0x8B30,Path('assets/grade.frag').read_bytes())]:
    shader=G.glCreateShader(kind);src=c.c_char_p(code)
    G.glShaderSource(shader,1,c.byref(src),None)
    G.glCompileShader(shader)
    ok=I();G.glGetShaderiv(shader,0x8B81,c.byref(ok))
    log=c.create_string_buffer(2048);G.glGetShaderInfoLog(shader,2048,None,log)
    assert ok.value,log.value
    G.glAttachShader(pr,shader)
G.glLinkProgram(pr)
G.glGetProgramiv(pr,0x8B82,c.byref(ok))
G.glGetProgramInfoLog(pr,2048,None,log)
assert ok.value,log.value
print('GLES shader pair compiled and linked')
with zipfile.ZipFile('build/Gate21.apk') as z:
    assert z.testzip() is None
    assert len([name for name in z.namelist() if name.endswith('.rgb')])==8
    for path in Path('assets').rglob('*'):
        if path.is_file():assert z.read(str(path))==path.read_bytes()
print('All eight LUTs and shader match the APK')
# Replace only the external camera sampler with a synthetic 2D texture for readback.
surface=fn(E,'eglCreatePbufferSurface',P,P,P,P)(d,cfg,(I*5)(0x3057,4,0x3056,1,0x3038))
assert surface and fn(E,'eglMakeCurrent',I,P,P,P,P)(d,surface,surface,ctx)
pr=G.glCreateProgram()
frag=Path('assets/grade.frag').read_bytes().split(b'\n',1)[1].replace(b'samplerExternalOES',b'sampler2D')
for kind,code in [(0x8B31,('attribute vec4 '+vertex).encode()),(0x8B30,frag)]:
    shader=G.glCreateShader(kind);src=c.c_char_p(code)
    G.glShaderSource(shader,1,c.byref(src),None);G.glCompileShader(shader);G.glAttachShader(pr,shader)
G.glLinkProgram(pr);G.glUseProgram(pr)
pos=G.glGetAttribLocation(pr,b'pos')
verts=(c.c_float*8)(-1,-1,1,-1,-1,1,1,1)
G.glVertexAttribPointer(pos,2,0x1406,0,0,verts);G.glEnableVertexAttribArray(pos)
G.glUniformMatrix4fv(G.glGetUniformLocation(pr,b'tx'),1,0,(c.c_float*16)(*[int(i%5==0) for i in range(16)]))
for unit,key in enumerate([b'cam',b'lut']):
    G.glUniform1i(G.glGetUniformLocation(pr,key),unit)
    G.glActiveTexture(0x84C0+unit)
    tex=I();G.glGenTextures(1,c.byref(tex));G.glBindTexture(0xDE1,tex)
    for mode in [0x2800,0x2801]:G.glTexParameteri(0xDE1,mode,0x2601)
    if unit==0:
        colors=[(0,0,0),(255,0,0),(0,255,255),(255,255,255)]
        G.glTexImage2D(0xDE1,0,0x1907,4,1,0,0x1907,0x1401,bytes(sum(colors,())))
G.glUniform1f(G.glGetUniformLocation(pr,b'strength'),c.c_float(1))
G.glPixelStorei(0xCF5,1);G.glViewport(0,0,4,1)
for path in Path('assets/looks').glob('*.rgb'):
    data=path.read_bytes()
    G.glTexImage2D(0xDE1,0,0x1907,1089,33,0,0x1907,0x1401,data)
    G.glDrawArrays(5,0,4)
    out=(c.c_ubyte*16)();G.glReadPixels(0,0,4,1,0x1908,0x1401,out)
    assert G.glGetError()==0
    for i,(r,g,b) in enumerate(colors):
        j=(r+33*b+1089*g)*32//255*3
        assert max(abs(data[j+k]-out[4*i+k]) for k in range(3))<=5,(path,i,list(out),data[j:j+3])
print('32 GPU color checks passed')
