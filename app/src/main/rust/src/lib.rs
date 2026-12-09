//! Studio Niko adapter; vendored craft-sniff source remains unchanged.
use craft_sniff::{identify, HEAD};
fn describe(head: &[u8]) -> String {
    match identify(head) {
        None => "unknown\tapplication/octet-stream\tUnknown".to_owned(),
        Some(k) => format!("{}\t{}\t{:?}",k.extension(),k.mime_type(),k.family()),
    }
}
/// # Safety
/// Caller provides valid nonoverlapping buffers for len and capacity bytes.
#[unsafe(no_mangle)]
pub unsafe extern "C" fn niko_craft_identify(input:*const u8,len:usize,output:*mut u8,capacity:usize)->i32 {
    if input.is_null() || output.is_null() || len>HEAD || capacity<2 || capacity>256 {return -1;}
    let s=describe(unsafe{std::slice::from_raw_parts(input,len)});
    if s.len()>=capacity{return -1;}
    unsafe{std::ptr::copy_nonoverlapping(s.as_ptr(),output,s.len());*output.add(s.len())=0;}
    s.len() as i32
}
#[cfg(test)]
mod tests{
    use super::*;
    #[test] fn signatures_and_bounds(){
        assert_eq!(craft_sniff::Kind::ALL.len(),58);
        assert_eq!(describe(b"fLaC"),"flac\taudio/flac\tAudio");
        assert_eq!(describe(b"plain text"),"unknown\tapplication/octet-stream\tUnknown");
        let mut out=[0u8;256];let b=b"%PDF-1.7";
        let n=unsafe{niko_craft_identify(b.as_ptr(),b.len(),out.as_mut_ptr(),out.len())};
        assert_eq!(&out[..n as usize],b"pdf\tapplication/pdf\tDocument");
        assert_eq!(out[n as usize],0);
        assert_eq!(unsafe{niko_craft_identify(b.as_ptr(),4097,out.as_mut_ptr(),out.len())},-1);
        assert_eq!(unsafe{niko_craft_identify(b.as_ptr(),b.len(),out.as_mut_ptr(),2)},-1);
    }
}

mod audio;

mod image;

mod mesh;
