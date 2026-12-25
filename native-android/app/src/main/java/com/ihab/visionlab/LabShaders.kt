package com.ihab.visionlab

/* GPU programs of the experimental live view. Light is mixed in linear space (the sRGB textures convert by themselves). */
object LabGl {
    const val VERT = """#version 300 es
layout(location=0) in vec2 a;
out vec2 v;
void main(){ v = a*.5+.5; gl_Position = vec4(a,0.,1.); }"""

    /* camera frame -> upright picture that covers the screen, sRGB -> linear */
    const val CAM = """#version 300 es
#extension GL_OES_EGL_image_external_essl3 : require
precision highp float;
uniform samplerExternalOES uCam;
uniform mat4 uTex;     // from SurfaceTexture
uniform mat2 uRot;     // screen -> upright-in-portrait
uniform vec2 uRes;     // target size
uniform vec2 uImg;     // size of the portrait picture, scaled to cover, in target pixels
in vec2 v; out vec4 o;
void main(){
  vec2 n = uRot*((v-.5)*uRes)/uImg+.5;
  vec3 c = texture(uCam,(uTex*vec4(n,0.,1.)).xy).rgb;
  o = vec4(mix(c/12.92,pow((c+.055)/1.055,vec3(2.4)),step(.04045,c)),1.);
}"""

    /* one step of the blur pyramid: half size, five smooth taps */
    const val DOWN = """#version 300 es
precision highp float;
uniform sampler2D uSrc;
in vec2 v; out vec4 o;
void main(){
  vec2 h = 1./vec2(textureSize(uSrc,0));
  o = (texture(uSrc,v)*4.+texture(uSrc,v+h)+texture(uSrc,v-h)+texture(uSrc,v+vec2(h.x,-h.y))+texture(uSrc,v+vec2(-h.x,h.y)))/8.;
}"""

    /* the lens itself: bend and blur worked out in dioptres for every pixel */
    const val LENS = """#version 300 es
precision highp float;
uniform sampler2D u0,u1,u2,u3,u4,u5;
uniform vec2 uRes;      // picture size, px
uniform vec2 uC;        // lens centre, px
uniform float uK;       // px per mm of lens
uniform float uF;       // camera focal length, px (px per radian)
uniform float uV;       // what the target distance needs, D (1/metres)
uniform float uAdd;
uniform float uOn;      // 0 = no lens
uniform float uSv;      // 1 = single vision
uniform vec3 uFac;      // corridor, near, far width of this lens
uniform vec2 uTier;     // side blur growth, bend
uniform vec3 uFrame;    // half width, half height (mm), corner power
uniform vec2 uRc,uGk,uBend; // single vision: clear radius (mm), side blur growth, bend of lens A and lens B
uniform float uSplit;   // 1 = lens A on the left half, lens B on the right
uniform float uStr;     // side aberration for this prescription, D
uniform float uWarp;    // signed power that bends straight lines (+ for minus lenses)
in vec2 v; out vec4 o;
const float L = 14.;
const float M = 2.2;
const float PUPIL = .004;                              // 4 mm, normal indoor light
float sg(float z){ return 1./(1.+exp(-z)); }
float spl(float z){ return z>20. ? z : log(1.+exp(z)); }
float halfW(float y){
  float a = max(uAdd,.75);
  float wC = 1.3*M*uFac.x*L/(4.*a), wN = M*uFac.y*14./(a+.5), wD = M*uFac.z*28./(a+.5);
  return wC+(wD-wC)*sg((y+.28*L)/(.11*L))+(wN-wC)*sg((-y-.9*L)/(.11*L))+(1.2+uFac.z*1.6)*2.*spl(y/2.)+.5*spl((-y-L)/2.5);
}
vec4 bs(sampler2D t, vec2 uv){                          // smooth (B-spline) lookup, so the small levels never look blocky
  vec2 s = vec2(textureSize(t,0)); vec2 p = uv*s-.5; vec2 f = fract(p); p -= f;
  vec2 f2 = f*f, f3 = f2*f;
  vec2 w0 = (1.-f)*(1.-f)*(1.-f)/6., w1 = (4.-6.*f2+3.*f3)/6., w2 = (1.+3.*f+3.*f2-3.*f3)/6., w3 = f3/6.;
  vec2 g0 = w0+w1, g1 = w2+w3;
  vec2 a = (p-.5+w1/g0)/s, b = (p+1.5+w3/g1)/s;
  return (textureLod(t,a,0.)*g0.x+textureLod(t,vec2(b.x,a.y),0.)*g1.x)*g0.y+(textureLod(t,vec2(a.x,b.y),0.)*g0.x+textureLod(t,b,0.)*g1.x)*g1.y;
}
vec4 lv(int n, vec2 uv){
  if(n==0) return textureLod(u0,uv,0.);
  if(n==1) return bs(u1,uv);
  if(n==2) return bs(u2,uv);
  if(n==3) return bs(u3,uv);
  if(n==4) return bs(u4,uv);
  return bs(u5,uv);
}
const float SG[6] = float[6](0.,1.40,2.95,6.0,12.0,24.0);  // measured blur of each level, px
vec3 blurAt(vec2 uv, float s){                          // s = blur (sigma, px); only two neighbouring levels are mixed
  int n = 0; for(int k=1;k<5;k++) if(s>SG[k]) n = k;
  float t = clamp((s*s-SG[n]*SG[n])/(SG[n+1]*SG[n+1]-SG[n]*SG[n]),0.,1.);
  return mix(lv(n,uv),lv(n+1,uv),t).rgb;
}
void main(){
  vec2 px = v*uRes; vec2 mm = (px-uC)/uK;
  float acc = max(0.,2.5-uAdd);                         // focusing power the eye still has
  float e = pow(pow(abs(mm.x)/uFrame.x,uFrame.z)+pow(abs(mm.y)/uFrame.y,uFrame.z),1./uFrame.z);
  float d = (e-1.)*uFrame.y;                            // mm outside the lens edge
  bool in_ = uOn>.5 && d<0.;
  float P = 0., ast = 0.; vec2 src = px;
  if(in_ && uSv<.5){
    float y = mm.y-3., x = mm.x;
    float t = clamp(-y/L,0.,1.);
    P = uAdd*t*t*(3.-2.*t);
    float dP = uAdd*6.*t*(1.-t)/L;                      // how fast the power grows, D per mm
    float iP = y>0. ? 0. : uAdd*(t>=1. ? L*.5+(-y-L) : L*(t*t*t-.5*t*t*t*t));
    // side astigmatism: 0.50 D at the edge of the clear width, then it grows per mm (about 2 x power growth, Minkwitz)
    float hw = halfW(y); float r = abs(x)/hw;
    float a = r<1. ? .5*r*r : .5+(abs(x)-hw)*uAdd*uTier.x*.6;
    float mx = max(.001,uAdd*(.5+2.6*uTier.x));
    ast = min(1.,uAdd*2.)*mx*(1.-exp(-a/mx));
    // the prism of the added power: enlarges the reading area and bends straight lines at the sides
    vec2 g = vec2(x*P, -iP - .5*x*x*dP*uTier.y);
    src = px-27.*.001*g*uK;
  }
  float side = (uSplit>.5 && mm.x>0.) ? 1. : 0.;
  float rc = side<.5 ? uRc.x : uRc.y, gain = 1.;
  if(in_ && uSv>.5){
    // clear inside the radius of this design, then side blur and line bending grow towards the edge
    float gk = side<.5 ? uGk.x : uGk.y;
    float r = length(mm); float o_ = max(0.,r-rc); float mx = uStr*(.5+4.*gk);
    ast = mx*(1.-exp(-o_*o_/(o_+2.)*.16*(gk/.17)/mx));
    src = uC+(px-uC)*(1.+uWarp*(side<.5 ? uBend.x : uBend.y)*.012*r*r/676.);
    gain = 3.;                                          // the screen shows the world about 3x smaller than the eye sees it
  }
  float E = uV-P;
  float dS = E>0. ? max(0.,E-acc) : -E;
  float B = gain*sqrt(dS*dS+.25*ast*ast);                    // total blur, dioptres
  float R = .5*PUPIL*B*uF;                              // blur circle radius, px
  vec3 c = blurAt(src/uRes, R*.5);
  if(uOn>.5){
    float w = 1./uK;
    c *= 1.-.10*smoothstep(-1.4,0.,d)*step(d,0.);       // the edge of the glass
    float rim = smoothstep(-w,w,d)*(1.-smoothstep(1.7-w,1.7+w,d));
    float hi = smoothstep(.25,.6,d)*(1.-smoothstep(.6,1.05,d));
    c = mix(c,vec3(.006,.007,.012)+hi*.05,rim);
    if(uSv>.5 && d<0.){
      vec3 ring = side<.5 ? vec3(.014,.638,.254) : vec3(1.,.323,.027);   // green = A, orange = B
      c = mix(c,ring,.85*(1.-smoothstep(.22-w*.5,.22+w*.5,abs(length(mm)-rc))));
      if(uSplit>.5) c = mix(c,vec3(.8),1.-smoothstep(.12,.12+w,abs(mm.x)));
    }
  }
  c = clamp(c,0.,1.);
  o = vec4(mix(c*12.92,1.055*pow(c,vec3(1./2.4))-.055,step(.0031308,c)),1.);
}"""
}
