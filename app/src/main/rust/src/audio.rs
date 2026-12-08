//! Studio Niko: bounded PCM16 WAV/AIFF adapter around original Craft sinc resampling.
use craft_audio_resample::offline::resample;
const RATES:[u32;9]=[8000,16000,22050,24000,32000,44100,48000,88200,96000];
const MAX_INPUT:usize=12_000_000;
const MAX_OUTPUT:usize=6_000_000;
const MAX_SECONDS:usize=30;
type Result<T>=std::result::Result<T,()>;
#[derive(Clone,Copy,PartialEq,Debug)]
enum Format{Wav,Aiff}
struct Pcm{rate:u32, channels:Vec<Vec<f32>>}
fn read16(b:&[u8],little:bool)->Result<u16>{
    let a:[u8;2]=b.try_into().map_err(|_|())?;
    Ok(if little{u16::from_le_bytes(a)}else{u16::from_be_bytes(a)})
}
fn read32(b:&[u8],little:bool)->Result<u32>{
    let a:[u8;4]=b.try_into().map_err(|_|())?;
    Ok(if little{u32::from_le_bytes(a)}else{u32::from_be_bytes(a)})
}
fn rate80(rate:u32)->[u8;10]{
    let exponent=31-rate.leading_zeros();
    let mut b=[0;10];
    b[..2].copy_from_slice(&((16383+exponent) as u16).to_be_bytes());
    b[2..].copy_from_slice(&((rate as u64)<<(63-exponent)).to_be_bytes());
    b
}
fn decode(b:&[u8])->Result<Pcm>{
    if b.len()<12 || b.len()>MAX_INPUT{return Err(());}
    let format=match (&b[..4],&b[8..12]){(b"RIFF",b"WAVE")=>Format::Wav,(b"FORM",b"AIFF")=>Format::Aiff,_=>return Err(())};
    let little=format==Format::Wav;
    let end=(read32(&b[4..8],little)? as usize).checked_add(8).ok_or(())?;
    if end!=b.len(){return Err(());}
    let mut pos=12usize;let mut info=None;let mut data=None;let mut count=0;
    while pos<end{
        count+=1;if count>1024{return Err(());}
        let start=pos.checked_add(8).ok_or(())?;
        let header=b.get(pos..start).ok_or(())?;
        let size=read32(&header[4..],little)? as usize;
        let next=start.checked_add(size).ok_or(())?;
        let chunk=b.get(start..next).ok_or(())?;
        match (format,&header[..4]){
            (Format::Wav,b"fmt ")|(Format::Aiff,b"COMM")=>{
                if info.replace(chunk).is_some(){return Err(());}
            },
            (Format::Wav,b"data")|(Format::Aiff,b"SSND")=>{
                if data.replace(chunk).is_some(){return Err(());}
            },
            _=>{}
        }
        pos=next.checked_add(size%2).ok_or(())?;
        if pos>end{return Err(());}
    }
    let f=info.ok_or(())?;let d=data.ok_or(())?;
    let (n,rate,frames,raw)=if little{
        if f.len()<16||read16(&f[..2],true)?!=1||read16(&f[14..16],true)?!=16{return Err(());}
        let n=read16(&f[2..4],true)? as usize;
        let rate=read32(&f[4..8],true)?;
        if !(1..=2).contains(&n)||!RATES.contains(&rate){return Err(());}
        if read16(&f[12..14],true)? as usize!=n*2||read32(&f[8..12],true)?!=rate*n as u32*2||d.len()%(n*2)!=0{return Err(());}
        (n,rate,d.len()/(n*2),d)
    }else{
        if f.len()!=18||d.len()<8||read16(&f[6..8],false)?!=16{return Err(());}
        let n=read16(&f[..2],false)? as usize;
        if !(1..=2).contains(&n){return Err(());}
        let rate=RATES.into_iter().find(|r|rate80(*r)==f[8..18]).ok_or(())?;
        let frames=read32(&f[2..6],false)? as usize;
        let offset=read32(&d[..4],false)? as usize;
        let start=8usize.checked_add(offset).ok_or(())?;
        let raw=d.get(start..).ok_or(())?;
        if frames.checked_mul(n*2).ok_or(())?!=raw.len(){return Err(());}
        (n,rate,frames,raw)
    };
    if frames==0||frames>rate as usize*MAX_SECONDS{return Err(());}
    let mut channels:Vec<Vec<f32>>=(0..n).map(|_|Vec::with_capacity(frames)).collect();
    for frame in raw.chunks_exact(n*2){
        for (c,v) in channels.iter_mut().zip(frame.chunks_exact(2)){
            c.push((read16(v,little)? as i16) as f32/32768.0);
        }
    }
    Ok(Pcm{rate,channels})
}
fn encode(p:&Pcm,format:Format)->Result<Vec<u8>>{
    let n=p.channels.len();let frames=p.channels.first().ok_or(())?.len();
    if !(1..=2).contains(&n)||frames==0||frames>p.rate as usize*MAX_SECONDS||p.channels.iter().any(|c|c.len()!=frames){return Err(());}
    let bytes=frames.checked_mul(n*2).ok_or(())?;
    let header=if format==Format::Wav{44}else{54};
    if bytes+header>MAX_OUTPUT{return Err(());}
    let mut b=Vec::with_capacity(bytes+header);
    let sz=bytes as u32;
    if format==Format::Wav{
        b.extend(b"RIFF");b.extend((sz+36).to_le_bytes());b.extend(b"WAVEfmt ");b.extend(16u32.to_le_bytes());
        b.extend(1u16.to_le_bytes());b.extend((n as u16).to_le_bytes());b.extend(p.rate.to_le_bytes());
        b.extend((p.rate*n as u32*2).to_le_bytes());b.extend((n as u16*2).to_le_bytes());b.extend(16u16.to_le_bytes());
        b.extend(b"data");b.extend(sz.to_le_bytes());
    }else{
        b.extend(b"FORM");b.extend((sz+46).to_be_bytes());b.extend(b"AIFFCOMM");b.extend(18u32.to_be_bytes());
        b.extend((n as u16).to_be_bytes());b.extend((frames as u32).to_be_bytes());b.extend(16u16.to_be_bytes());b.extend(rate80(p.rate));
        b.extend(b"SSND");b.extend((sz+8).to_be_bytes());b.extend([0u8;8]);
    }
    for i in 0..frames{
        for c in &p.channels{
            let v=(c[i]*32768.0).round().clamp(-32768.0,32767.0) as i16;
            if format==Format::Wav{b.extend(v.to_le_bytes())}else{b.extend(v.to_be_bytes())}
        }
    }
    Ok(b)
}
fn convert(input:&[u8],format:Format,rate:u32,normalize:bool)->Result<Vec<u8>>{
    if ![44100,48000].contains(&rate){return Err(());}
    let pcm=decode(input)?;
    let slices:Vec<&[f32]>=pcm.channels.iter().map(Vec::as_slice).collect();
    let mut channels=resample(&slices,pcm.rate,rate).ok_or(())?;
    let peak=channels.iter().flatten().map(|x|x.abs()).fold(0.0f32,f32::max);
    let target=10f32.powf(-1.0/20.0);
    // Shared channel gain preserves stereo balance; no more than +12 dB amplification.
    let gain=if normalize&&peak>0.0{(target/peak).min(10f32.powf(12.0/20.0))}else if peak>1.0{1.0/peak}else{1.0};
    for x in channels.iter_mut().flatten(){*x*=gain;}
    encode(&Pcm{rate,channels},format)
}
/// # Safety
/// Caller owns valid, disjoint buffers for len/capacity bytes. No pointers retained.
#[unsafe(no_mangle)]
pub unsafe extern "C" fn niko_craft_audio(input:*const u8,len:usize,output:*mut u8,capacity:usize,format:u32,rate:u32,normalize:u32)->i32{
    if input.is_null()||output.is_null()||len>MAX_INPUT||capacity>MAX_OUTPUT||normalize>1{return -1;}
    let fmt=match format{0=>Format::Wav,1=>Format::Aiff,_=>return -1};
    let b=unsafe{std::slice::from_raw_parts(input,len)};
    match convert(b,fmt,rate,normalize!=0){
        Ok(out) if out.len()<=capacity=>{unsafe{std::ptr::copy_nonoverlapping(out.as_ptr(),output,out.len())};out.len() as i32},
        _=>-1
    }
}
#[cfg(test)]
mod tests{
    use super::*;
    #[test]fn roundtrip_and_resample(){
        let x:Vec<f32>=(0..4410).map(|i|0.25*(2.0*std::f32::consts::PI*440.0*i as f32/44100.0).sin()).collect();
        let original=encode(&Pcm{rate:44100,channels:vec![x.clone(),x.iter().map(|x|x*0.5).collect()]},Format::Wav).unwrap();
        let aiff=convert(&original,Format::Aiff,48000,true).unwrap();
        let decoded=decode(&aiff).unwrap();assert_eq!(decoded.rate,48000);assert_eq!(decoded.channels.len(),2);assert_eq!(decoded.channels[0].len(),4800);
        let peak=|c:&[f32]|c.iter().map(|x|x.abs()).fold(0.0f32,f32::max);
        assert!((peak(&decoded.channels[0])-10f32.powf(-1.0/20.0)).abs()<0.0001);
        assert!((peak(&decoded.channels[1])/peak(&decoded.channels[0])-0.5).abs()<0.001);
        let back=decode(&convert(&aiff,Format::Wav,44100,false).unwrap()).unwrap();
        assert_eq!(back.channels[0].len(),4410);
        assert_eq!(back.rate,44100);
        for n in 0..original.len().min(128){assert!(decode(&original[..n]).is_err());}
        assert!(convert(&original,Format::Wav,96000,false).is_err());
    }
    #[test]fn exact_same_rate_and_malformed(){
        let p=Pcm{rate:48000,channels:vec![vec![-1.0,0.0,0.5,32767.0/32768.0]]};
        let b=encode(&p,Format::Wav).unwrap();
        assert_eq!(convert(&b,Format::Wav,48000,false).unwrap(),b);
        let mut bad=b.clone();bad[20]=3;assert!(decode(&bad).is_err());
        let mut bad=b.clone();bad[40..44].copy_from_slice(&u32::MAX.to_le_bytes());assert!(decode(&bad).is_err());
        let silent=encode(&Pcm{rate:48000,channels:vec![vec![0.0;48]]},Format::Wav).unwrap();
        assert_eq!(convert(&silent,Format::Wav,48000,true).unwrap(),silent);
    }
}
