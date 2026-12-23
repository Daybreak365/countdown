#include <algorithm>
#include <cmath>
#include <stdint.h>
#include <vector>
#include <cstdio>
using namespace std;
struct P {float x,y,z,u,v;};
struct Tex {int64_t addr,w,h;};
inline P inter(P a, P b,float t){
 return {a.x+(b.x-a.x)*t,a.y+(b.y-a.y)*t,a.z+(b.z-a.z)*t,a.u+(b.u-a.u)*t,a.v+(b.v-a.v)*t};
}
const float Z0=.024f;
struct Renderer{
 int W,H;
 const float *m;
 uint32_t *pixels;
 float *depth;
 const Tex *tex;
 void paint(const float *q){
    int n=4;
    P p[8],s[8];
    int vis=0;
    for(int i=0;i<4;i++){
        float x=q[i*3],y=q[3*i+1],z=q[3*i+2];
        p[i]={x*m[0]+y*m[1]+z*m[2]+m[3],x*m[4]+y*m[5]+z*m[6]+m[7],x*m[8]+y*m[9]+z*m[10]+m[11],float(i==1||i==2),float(i>=2)};
        vis+=p[i].z>=Z0;
    }
    if(vis==0)return;
    if(vis<4){
        n=0;
        P a=p[3];bool in=a.z>=Z0;
        for(int j=0;j<4;j++){
            P b=p[j];bool ni=b.z>=Z0;
            if(ni!=in)s[n++]=inter(a,b,(Z0-a.z)/(b.z-a.z));
            if(ni)s[n++]=b;
            a=b;in=ni;
        }
        for(int i=0;i<n;i++)p[i]=s[i];
    }
    float l=W,h=0,ymin=H,ymax=0;
    int tid=q[12];int tw=1,th=1;
    const uint32_t *sam=nullptr;
    if(tid>=0){auto T=tex[tid];sam=(const uint32_t*)T.addr;tw=T.w;th=T.h;}
    for(int i=0;i<n;i++){
        auto &a=p[i];a.z=1/a.z;a.x=W*.5f+a.x*a.z;a.y=H*.5f+a.y*a.z;a.u*=a.z*tw;a.v*=a.z*th;
        l=min(l,a.x);h=max(h,a.x);ymin=min(ymin,a.y);ymax=max(ymax,a.y);
    }
    if(h<.5f||l>=W-.5f||ymax<.5f||ymin>=H-.5f)return;
    int y0=max(0,int(ceilf(ymin-.5f))),y1=min(H,int(ceilf(ymax-.5f)));
    int r=clamp(int(q[13]*256),0,384),g=clamp(int(q[14]*256),0,384),b=clamp(int(q[15]*256),0,384);
    bool full=r==256&&g==256&&b==256;
    uint32_t fixed=min(255,r) | min(255,g)<<8 | min(255,b)<<16 | 0xff000000u;
    for(int y=y0;y<y1;y++){
        float yy=y+.5f;
        P left,right;
        left.x=1e10f;right.x=-1e10f;
        for(int j=0;j<n;j++){
            P a=p[j],b1=p[j+1==n?0:j+1];
            if((a.y<=yy)==(b1.y<=yy))continue;
            P t=inter(a,b1,(yy-a.y)/(b1.y-a.y));
            if(t.x<left.x)left=t;
            if(t.x>right.x)right=t;
        }
        if(right.x<=left.x)continue;
        int a=max(0,int(ceilf(left.x-.5f))),e=min(W,int(ceilf(right.x-.5f)));
        if(e<=a)continue;
        float inv=1/(right.x-left.x);
        float dz=(right.z-left.z)*inv,du=(right.u-left.u)*inv,dv=(right.v-left.v)*inv;
        int base=y*W;
        for(int x=a;x<e;x++){
            float f=(x+.5f-left.x);int at=base+x;
            float z=left.z+dz*f;
            if(z<depth[at])continue;
            uint32_t color=fixed;
            if(sam){
                float rz=1/z;
                float u=(left.u+du*f)*rz,v=(left.v+dv*f)*rz;
                int iu=clamp(int(u),0,tw-1),iv=clamp(int(v),0,th-1);
                uint32_t t=sam[iv*tw+iu];if((t>>24)<100)continue;
                if(full)color=t|0xff000000u;
                else{
                    int cr=((t&255)*r)>>8,cg=(((t>>8)&255)*g)>>8,cb=(((t>>16)&255)*b)>>8;
                    color=min(255,cr) | min(255,cg)<<8 | min(255,cb)<<16 | 0xff000000u;
                }
            }
            pixels[at]=color;depth[at]=z;
        }
    }
 }
};
extern "C" void render(int w,int h,const float*mat,uint32_t *im,const Tex* tex,const int64_t* geom,int n){
    vector<float> depth(w*h,0);
    Renderer r={w,h,mat,im,depth.data(),tex};
    for(int i=0;i<n;i++){
        auto *v=(const float*)geom[2*i];
        for(int j=0;j<geom[2*i+1];j++)r.paint(v+16*j);
    }
}
extern "C" void downsample(int w,int h,uint32_t *in,uint32_t *out){
 for(int y=0;y<h;y++) for(int x=0;x<w;x++){
    auto a=in+(4*w*y+2*x);
    auto redblue=[](unsigned v){return v&0xff00ff;};
    auto green=[](unsigned v){return v&0xff00;};
    unsigned r=redblue(a[0])+redblue(a[1])+redblue(a[2*w])+redblue(a[2*w+1]);
    unsigned g=green(a[0])+green(a[1])+green(a[2*w])+green(a[2*w+1]);
    out[y*w+x]=0xff000000u|redblue((r+0x20002)>>2)|green((g+0x200)>>2);
 }
}
