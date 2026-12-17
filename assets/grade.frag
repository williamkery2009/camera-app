#extension GL_OES_EGL_image_external : require
precision highp float;
uniform samplerExternalOES cam;
uniform sampler2D lut;
uniform float strength;
varying vec2 uv;
vec3 sampleSlice(vec3 p,float blue){
    return texture2D(lut,vec2((p.r+33.*blue+.5)/1089.,(p.g+.5)/33.)).rgb;
}
void main(){
    vec3 color=clamp(texture2D(cam,uv).rgb,0.,1.);
    vec3 p=color*32.;
    float z=floor(p.b);
    vec3 graded=mix(sampleSlice(p,z),sampleSlice(p,min(32.,z+1.)),p.b-z);
    gl_FragColor=vec4(mix(color,graded,strength),1.);
}
