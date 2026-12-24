// Draws the block grid without the game: g++ -O3 -march=native -shared -fPIC -fopenmp render.cpp
#include <cmath>
#include <cstdint>
#include <algorithm>
#include <cstdlib>
struct Block { float top[3], side[3]; float alpha, glow; int32_t shape; };  // shape: 0 air, 1..255 octants, 256 thin post, 257 plant
struct V { float x, y, z; };
static V operator+(V a, V b) { return {a.x+b.x,a.y+b.y,a.z+b.z}; }
static V operator*(V a, float s) { return {a.x*s,a.y*s,a.z*s}; }
static const uint16_t* A; static const Block* B; static int NX, NY, NZ;
static inline int at(int x,int y,int z){ return (x<0||y<0||z<0||x>=NX||y>=NY||z>=NZ)?0:A[((size_t)x*NY+y)*NZ+z]; }
static inline bool opaque(int x,int y,int z){ const Block&b=B[at(x,y,z)]; return b.shape==255&&b.alpha>=1; }
struct Hit { float t; int x,y,z,axis,sign; int id; };
static bool box(V o,V d,V lo,V hi,float&t,int&axis){
  float t0=-1e9,t1=1e9; int ax=0; const float*O=&o.x,*D=&d.x,*L=&lo.x,*H=&hi.x;
  for(int i=0;i<3;i++){ float inv=1/(D[i]==0?1e-9f:D[i]); float a=(L[i]-O[i])*inv,b=(H[i]-O[i])*inv; if(a>b)std::swap(a,b); if(a>t0){t0=a;ax=i;} t1=std::min(t1,b);}  
  if(t0>t1||t1<0) return false; t=std::max(t0,0.f); axis=ax; return true; }
// Walks through the grid from t; stops at the next block that the ray touches
static bool march(V o,V d,float t,float tmax,Hit&h,int skip,bool shadow){
  V p=o+d*t; int c[3]={(int)floorf(p.x),(int)floorf(p.y),(int)floorf(p.z)}; const float*O=&o.x,*D=&d.x; int st[3]; float tm[3],td[3]; int axis=h.axis;
  for(int i=0;i<3;i++){ st[i]=D[i]>0?1:-1; float inv=D[i]==0?1e9f:1/D[i]; td[i]=fabsf(inv); tm[i]=D[i]==0?1e9f:((c[i]+(D[i]>0))-O[i])*inv; }
  int N[3]={NX,NY,NZ};
  while(t<tmax){
    int id=at(c[0],c[1],c[2]);
    if(id&&id!=skip){ const Block&b=B[id];
      if(!(shadow&&b.alpha<0.6f)){
      if(b.shape==255){ h={t,c[0],c[1],c[2],axis,-st[axis],id}; return true; }
      float best=1e9; int ba=0; float tt; int aa; V base={(float)c[0],(float)c[1],(float)c[2]};
      if(b.shape<256){ for(int k=0;k<8;k++) if(b.shape>>k&1){ V lo=base+V{(k&1)*.5f,(k>>1&1)*.5f,(k>>2&1)*.5f}; if(box(o,d,lo,lo+V{.5f,.5f,.5f},tt,aa)&&tt<best){best=tt;ba=aa;} } }
      else { float m=b.shape==256?.34f:.25f; float hi=b.shape==256?1.f:.7f; if(!(shadow&&b.shape==257)&&box(o,d,base+V{m,0,m},base+V{1-m,hi,1-m},tt,aa)){best=tt;ba=aa;} }
      if(best<1e8){ h={best,c[0],c[1],c[2],ba,-st[ba],id}; return true; } } }
    axis=tm[0]<tm[1]?(tm[0]<tm[2]?0:2):(tm[1]<tm[2]?1:2); t=tm[axis]; tm[axis]+=td[axis]; c[axis]+=st[axis];
    if((st[axis]>0&&c[axis]>=N[axis])||(st[axis]<0&&c[axis]<0)) return false; }
  return false; }
extern "C" void render(const uint16_t*a,int nx,int ny,int nz,const Block*blocks,const float*cam,const float*look,float fov,int ortho,const float*sun,const float*sky,float fog,int w,int h,uint8_t*out){
  A=a;B=blocks;NX=nx;NY=ny;NZ=nz; V eye={cam[0],cam[1],cam[2]}; V f={look[0]-cam[0],look[1]-cam[1],look[2]-cam[2]}; float l=sqrtf(f.x*f.x+f.y*f.y+f.z*f.z); f=f*(1/l);
  V r={-f.z,0,f.x}; l=sqrtf(r.x*r.x+r.z*r.z); r=r*(1/l); V u={r.y*f.z-r.z*f.y,r.z*f.x-r.x*f.z,r.x*f.y-r.y*f.x}; V S={sun[0],sun[1],sun[2]}; l=sqrtf(S.x*S.x+S.y*S.y+S.z*S.z); S=S*(1/l);
  float k=ortho?fov/2:tanf(fov*M_PI/360);
  #pragma omp parallel for schedule(dynamic,4)
  for(int j=0;j<h;j++) for(int i=0;i<w;i++){
    float sx=(2*(i+.5f)/w-1)*k, sy=(1-2*(j+.5f)/h)*k*h/w; V o=eye,d; if(ortho){ o=eye+r*sx+u*sy; d=f; } else { d=f+r*sx+u*sy; float q=1/sqrtf(d.x*d.x+d.y*d.y+d.z*d.z); d=d*q; }
    float t0; int ax=0; float col[3]={0,0,0},T=1; float t=0; Hit hit{0,0,0,0,0,1,0}; int skip=0; bool any=false; float first=-1;
    if(box(o,d,V{0,0,0},V{(float)nx,(float)ny,(float)nz},t0,ax)){ t=t0+1e-3f; hit.axis=ax;
      for(int n=0;n<40&&T>.03f;n++){ if(!march(o,d,t,4000,hit,skip,false)) break; any=true; if(first<0) first=hit.t; const Block&b=B[hit.id]; const float*c=hit.axis==1&&hit.sign>0?b.top:b.side; V p=o+d*hit.t; V nrm={0,0,0}; (&nrm.x)[hit.axis]=hit.sign;
        float light; float gl=b.glow; if(gl>=1) light=1.15f; else { float nd=nrm.x*S.x+nrm.y*S.y+nrm.z*S.z; float sh=0; if(nd>0||b.shape>255){ Hit q{0,0,0,0,0,1,0}; V sp=p+nrm*.02f; if(!march(sp,S,0,500,q,0,true)) sh=b.shape>255?.7f:nd; }
          // open sky above and to the front, sampled in a few steps
          int occ=0; int cx=hit.x+(int)nrm.x,cy=hit.y+(int)nrm.y,cz=hit.z+(int)nrm.z; for(int e=0;e<8;e++){ static const int D8[8][3]={{1,0,0},{-1,0,0},{0,0,1},{0,0,-1},{1,1,0},{-1,1,0},{0,1,1},{0,1,-1}}; occ+=opaque(cx+D8[e][0],cy+D8[e][1],cz+D8[e][2]); }
          int near=0; for(int e=2;e<=24;e+=3) near+=opaque(cx,cy+e,cz);
          int lit=0; for(int e=0;e<27;e++) if(B[at(cx+(e%3-1)*2,cy+(e/3%3-1)*2,cz+(e/9-1)*2)].glow>0) lit++;
          float amb=(hit.axis==1?(hit.sign>0?.5f:.24f):(hit.axis==0?.36f:.43f))*(1-.055f*occ)*(1-.06f*near); light=amb+.62f*sh+std::min(lit,3)*.18f; }
        float al=b.alpha; unsigned s=(hit.x*7349u)^(hit.y*9151u)^(hit.z*6151u); s=(s^(s>>7))*2654435u; float jit=.96f+.08f*((s>>9)%64)/64.f; float fo=fog>0?1-expf(-powf(hit.t*fog,1.5f)):0;
        for(int q=0;q<3;q++) col[q]+=T*al*((c[q]*light*jit)*(1-fo)+sky[q]*fo); T*=1-al; skip=al<1?hit.id:0; t=hit.t+1e-3f; if(al<1&&B[hit.id].shape!=255) t+=.3f; } }
    uint8_t*px=out+4*((size_t)j*w+i); float g=.5f+.5f*(1-(float)j/h); if(ortho==2||fog<0){ float al=1-T; for(int q=0;q<3;q++) px[q]=std::clamp((al>0?col[q]/al:0)*255.f,0.f,255.f); px[3]=al*255; }
    else { for(int q=0;q<3;q++) px[q]=std::clamp((col[q]+T*sky[q]*(1.15f-.35f*g))*255.f,0.f,255.f); px[3]=255; } } }
