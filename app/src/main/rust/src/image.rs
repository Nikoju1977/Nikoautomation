//! Studio Niko bounded JPEG inspection adapter.
use craft_jpeg_probe::jpeg_probe::{probe_jpeg,strict_exif_orientation};
const MAX:usize=2*1024*1024;
fn inspect(b:&[u8])->Option<String>{
    if b.len()>MAX{return None;}
    let p=probe_jpeg(b).ok()?;
    Some(format!("{}\t{}\t{}\t{}\t{}",p.width,p.height,p.components,strict_exif_orientation(b),p.icc.is_some()))
}
/// # Safety
/// Caller provides valid disjoint buffers for len and capacity bytes.
#[unsafe(no_mangle)]
pub unsafe extern "C" fn niko_craft_jpeg(input:*const u8,len:usize,output:*mut u8,capacity:usize)->i32{
    if input.is_null()||output.is_null()||len>MAX||capacity<2||capacity>256{return -1;}
    let b=unsafe{std::slice::from_raw_parts(input,len)};
    match inspect(b){
        Some(s) if s.len()<capacity=>{unsafe{std::ptr::copy_nonoverlapping(s.as_ptr(),output,s.len());*output.add(s.len())=0;}s.len() as i32},
        _=>-1
    }
}
#[cfg(test)]
mod tests{
    use super::*;
    #[test]fn headers(){
        let b=b"\xff\xd8\xff\xc0\x00\x11\x08\x00\x02\x00\x03\x03\x01\x11\x00\x02\x11\x00\x03\x11\x00\xff\xda";
        assert_eq!(inspect(b).as_deref(),Some("3\t2\t3\t1\tfalse"));
        assert!(inspect(b"invalid").is_none());
    }
}
