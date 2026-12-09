#include <cassert>
#include <cstdint>
#include <cstddef>
#include <vector>
#include <cmath>
extern "C" size_t niko_meshopt_reduce(uint32_t*,const uint32_t*,size_t,const float*,size_t,size_t,float,uint32_t,float*);
int main(){
    const uint32_t side=17;
    std::vector<float> p;
    std::vector<uint32_t> idx;
    for(uint32_t y=0;y<side;y++)for(uint32_t x=0;x<side;x++){p.push_back(float(x)/(side-1));p.push_back(float(y)/(side-1));p.push_back(0);}
    for(uint32_t y=0;y<side-1;y++)for(uint32_t x=0;x<side-1;x++){uint32_t a=y*side+x,b=a+1,c=a+side,d=c+1;idx.insert(idx.end(),{a,b,d,a,d,c});}
    std::vector<uint32_t> out(idx.size());float error=-1;
    size_t n=niko_meshopt_reduce(out.data(),idx.data(),idx.size(),p.data(),p.size()/3,idx.size()/2,0.005f,1,&error);
    assert(n>=3&&n<idx.size()&&n%3==0&&error>=0&&error<=0.005001f);
    for(size_t i=0;i<n;i++)assert(out[i]<p.size()/3);
    std::vector<bool> used(p.size()/3);
    for(size_t i=0;i<n;i++)used[out[i]]=true;
    for(uint32_t y=0;y<side;y++)for(uint32_t x=0;x<side;x++)if(x==0||y==0||x==side-1||y==side-1)assert(used[y*side+x]);
    idx[0]=1000000;assert(niko_meshopt_reduce(out.data(),idx.data(),idx.size(),p.data(),p.size()/3,idx.size()/2,0.005f,1,&error)==0);
}
