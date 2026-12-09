#include "voice_window.h"
#include <cassert>
#include <iostream>
#include <limits>
#include <vector>
using namespace niko_voice;
int main() {
    assert(next_window(1600,0)==1600);
    assert(next_window(960000,0)==960000);
    assert(next_window(1120000,0)==480000);
    assert(next_window(1120000,480000)==480000);
    assert(next_window(1120000,960000)==160000);
    assert(next_window(960001,480000)==478400);
    assert(next_window(960001,958400)==1601);
    for (int total : {1600,1601,960000,960001,961599,961600,1120000,9600000}) {
        int offset=0, windows=0;
        while(offset<total){int n=next_window(total,offset);assert(n>=MIN_SAMPLES && n<=SHORT_LIMIT);if(total>SHORT_LIMIT)assert(n<=LONG_WINDOW);offset+=n;assert(offset<=total);assert(++windows<=21);}
        assert(offset==total);
    }
    assert(next_window(1599,0)==0);
    assert(next_window(TOTAL_LIMIT+1,0)==0);
    assert(next_window(1120000,1120000)==0);
    assert(next_window(1120000,-160)==0);
    assert(next_window(1120000,1)==0);
    float quiet[]={0.0f,-0.0f,0.0f};
    assert(digital_silence(quiet,3));
    assert(!digital_silence(nullptr,3));
    assert(!digital_silence(quiet,0));
    quiet[1]=1.0f/32768.0f;assert(!digital_silence(quiet,3));
    quiet[1]=-1.0f/32768.0f;assert(!digital_silence(quiet,3));
    quiet[1]=std::numeric_limits<float>::quiet_NaN();assert(!digital_silence(quiet,3));
    std::cout << "PASS: window planning, complete sample coverage, short tails, 10 ms offsets and exact digital silence" << std::endl;
}
