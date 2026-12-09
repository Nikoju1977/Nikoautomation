#include "meshoptimizer/src/meshoptimizer.h"
#include <cstddef>
#include <cstdint>
#include <cmath>

extern "C" size_t niko_meshopt_reduce(uint32_t* dest,const uint32_t* indices,size_t count,const float* xyz,size_t vertices,size_t target,float tolerance,uint32_t lock,float* error){
    if(!dest||!indices||!xyz||!error||vertices<3||vertices>150000||count<3||count>450000||count%3||
       target<3||target>count||target%3||!std::isfinite(tolerance)||tolerance<0||tolerance>0.05f||lock>1)return 0;
    for(size_t i=0;i<count;i++)if(indices[i]>=vertices)return 0;
    for(size_t i=0;i<vertices*3;i++)if(!std::isfinite(xyz[i]))return 0;
    try{
        size_t n=meshopt_simplify(dest,indices,count,xyz,vertices,3*sizeof(float),target,tolerance,lock?meshopt_SimplifyLockBorder:0,error);
        if(n==0||n>count||n%3||!std::isfinite(*error)||*error>tolerance+1e-6f)return 0;
        meshopt_optimizeVertexCache(dest,dest,n,vertices);
        return n;
    }catch(...){return 0;}
}
