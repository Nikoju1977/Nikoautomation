//! Bounded geometry-only conversion using Craft Mesh.
use craft_mesh::{self as cm,Corner,Limits,Mesh,Part,Scene};
const INPUT:usize=8*1024*1024;
const OUTPUT:usize=16*1024*1024;
fn limits()->Limits{Limits{max_vertices:150_000,max_triangles:150_000,max_face_corners:256,max_meshes:64,max_parts:256,max_materials:128,max_nodes:128,max_depth:24,max_data_bytes:INPUT,max_extras:32,max_morph_targets:8}}
fn read(b:&[u8],kind:u32,l:&Limits)->Result<Scene,String>{
    if b.is_empty()||b.len()>OUTPUT{return Err("file size".into());}
    let s=match kind{0=>cm::obj::read(b,l,&mut cm::no_external),1=>cm::stl::read(b,l),2=>cm::ply::read(b,l),3=>cm::gltf::read(b,l,&mut cm::no_external),_=>return Err("format".into())}.map_err(|e|e.to_string())?;
    s.validate().map_err(|e|e.to_string())?;
    if !s.external.is_empty()||!s.warnings.is_empty(){return Err("external resources or reader warnings".into());}
    if !s.skins.is_empty()||!s.animations.is_empty()||s.meshes.iter().any(|m|!m.morph_targets.is_empty()){return Err("animated scene".into());}
    Ok(s)
}
fn geometry(s:&Scene,l:&Limits)->Result<Scene,String>{
    let mut meshes=Vec::new();let mut vertices=0usize;let mut triangles=0usize;
    for (i,t) in s.instances(l).map_err(|e|e.to_string())?{
        let m=&s.meshes[i];if m.parts.is_empty(){return Err("point cloud unsupported".into());}
        vertices=vertices.checked_add(m.positions.len()).ok_or("vertices")?;
        if vertices>l.max_vertices||meshes.len()>=l.max_meshes{return Err("expanded geometry limit".into());}
        let positions:Vec<_>=m.positions.iter().map(|p|cm::transform_point(&t,*p)).collect();
        if positions.iter().flatten().any(|v|!v.is_finite()||v.abs()>1e6){return Err("coordinate limit".into());}
        let mut corners=Vec::new();
        for part in &m.parts{for mut tri in part.triangles_in(&m.positions){
            triangles+=1;if triangles>l.max_triangles{return Err("triangle limit".into());}
            if cm::is_mirror(&t){tri.swap(1,2);}
            let p=tri.map(|c|positions[c.position as usize]);if cm::face_normal(p).is_none(){return Err("degenerate triangle".into());}
            corners.extend(tri.map(|c|Corner::at(c.position)));
        }}
        if corners.is_empty(){return Err("empty mesh".into());}
        meshes.push(Mesh{name:format!("Mesh_{}",meshes.len()+1),positions,parts:vec![Part{corners,..Part::default()}],..Mesh::default()});
    }
    if triangles==0{return Err("empty scene".into());}
    let out=Scene::from_meshes(meshes,vec![]);out.validate().map_err(|e|e.to_string())?;Ok(out)
}
fn stats(s:&Scene)->Result<(usize,[f64;3],[f64;3]),String>{
    let mut count=0;let mut min=[f64::INFINITY;3];let mut max=[f64::NEG_INFINITY;3];
    for m in &s.meshes{for part in &m.parts{for tri in part.triangles_in(&m.positions){count+=1;for c in tri{let p=m.positions.get(c.position as usize).ok_or("index")?;for a in 0..3{min[a]=min[a].min(p[a]);max[a]=max[a].max(p[a]);}}}}}
    if count==0{return Err("empty geometry".into());}Ok((count,min,max))
}
fn convert(b:&[u8],input:u32,output:u32)->Result<Vec<u8>,String>{
    if b.len()>INPUT{return Err("input limit".into());}
    let l=limits();let scene=geometry(&read(b,input,&l)?,&l)?;encode(&scene,output,&l)
}
fn encode(scene:&Scene,output:u32,l:&Limits)->Result<Vec<u8>,String>{
    let (n,min,max)=stats(scene)?;
    let out=match output{0=>cm::obj::write(&scene,None,&l).map(|s|s.into_bytes()),1=>cm::stl::write_binary(&scene,"Niko geometry",&l),3=>cm::gltf::write_glb(&scene,&l),_=>return Err("output format".into())}.map_err(|e|e.to_string())?;
    if out.len()>OUTPUT{return Err("output limit".into());}
    let actual=geometry(&read(&out,output,l)?,l)?;let (nn,lo,hi)=stats(&actual)?;
    let same=|a:f64,b:f64|(a-b).abs()<=1e-5*(1.0+a.abs().max(b.abs()));
    if n!=nn||(0..3).any(|a|!same(min[a],lo[a])||!same(max[a],hi[a])){return Err("verification mismatch".into());}
    Ok(out)
}
/// # Safety
/// Caller provides valid disjoint buffers, bounded as specified.
#[unsafe(no_mangle)]
pub unsafe extern "C" fn niko_craft_mesh(input:*const u8,len:usize,output:*mut u8,capacity:usize,from:u32,to:u32)->i32{
    if input.is_null()||output.is_null()||len>INPUT||capacity>OUTPUT{return -1;}
    let b=unsafe{std::slice::from_raw_parts(input,len)};
    match convert(b,from,to){Ok(out) if out.len()<=capacity=>{unsafe{std::ptr::copy_nonoverlapping(out.as_ptr(),output,out.len())};out.len() as i32},_=>-1}
}
#[cfg(test)]
mod tests{
    use super::*;
    const OBJ:&[u8]=b"v 0 0 0\nv 1 0 0\nv 0 1 0\nf 1 2 3\n";
    const PLY:&[u8]=b"ply\nformat ascii 1.0\nelement vertex 3\nproperty float x\nproperty float y\nproperty float z\nelement face 1\nproperty list uchar int vertex_indices\nend_header\n0 0 0\n1 0 0\n0 1 0\n3 0 1 2\n";
    #[test]fn roundtrip(){let stl=convert(OBJ,0,1).unwrap();assert_eq!(stl.len(),134);let glb=convert(&stl,1,3).unwrap();assert_eq!(&glb[..4],b"glTF");assert!(convert(&glb,3,0).is_ok());assert!(convert(PLY,2,3).is_ok());}
    #[test]fn reject_invalid(){assert!(convert(b"v 0 0 0\n",0,3).is_err());assert!(convert(b"v 0 0 0\nv 1 0 0\nv 2 0 0\nf 1 2 3\n",0,1).is_err());assert!(convert(OBJ,0,2).is_err());assert!(convert(b"mtllib ../../secret.mtl\nv 0 0 0\nv 1 0 0\nv 0 1 0\nf 1 2 3\n",0,3).is_err());assert!(convert(&[0;84],1,3).is_err());}
}


// The real meshoptimizer callback is passed by the C++ JNI bridge. Host Rust
// tests remain independent of native linking; the C++ host test exercises the actual engine.
type Reduce=unsafe extern "C" fn(*mut u32,*const u32,usize,*const f32,usize,usize,f32,u32,*mut f32)->usize;
fn optimize(b:&[u8],input:u32,output:u32,keep:u32,ppm:u32,lock:u32,reduce:Reduce)->Result<(Vec<u8>,[u32;3]),String>{
    if b.len()>INPUT||![25,50,75].contains(&keep)||![5000,20000,50000].contains(&ppm)||lock>1{return Err("optimization parameters".into());}
    let l=limits();
    let mut scene=geometry(&read(b,input,&l)?,&l)?;
    let (before,_,_)=stats(&scene)?;
    let tolerance=ppm as f32/1_000_000.0;
    let mut worst=0f32;
    for m in &mut scene.meshes{
        // Compact input first, so unused vertices do not influence the error scale.
        let mut remap=vec![u32::MAX;m.positions.len()];
        let mut positions=Vec::new();let mut indices=Vec::new();
        for part in &m.parts{for c in &part.corners{
            let i=c.position as usize;
            if remap[i]==u32::MAX{remap[i]=positions.len() as u32;positions.push(m.positions[i]);}
            indices.push(remap[i]);
        }}
        let mut lo=[f64::INFINITY;3];let mut hi=[f64::NEG_INFINITY;3];
        for p in &positions{for a in 0..3{lo[a]=lo[a].min(p[a]);hi[a]=hi[a].max(p[a]);}}
        let scale=(0..3).map(|a|hi[a]-lo[a]).fold(0.0,f64::max);
        if !scale.is_finite()||scale<=0.0{return Err("invalid scale".into());}
        let xyz:Vec<f32>=positions.iter().flat_map(|p|(0..3).map(|a|((p[a]-lo[a])/scale) as f32)).collect();
        let target=((indices.len()/3*keep as usize/100).max(1))*3;
        let mut reduced=vec![0u32;indices.len()];let mut error=-1f32;
        // SAFETY: disjoint arrays are sized for the complete original triangle list.
        let n=unsafe{reduce(reduced.as_mut_ptr(),indices.as_ptr(),indices.len(),xyz.as_ptr(),positions.len(),target,tolerance,lock,&mut error)};
        if n==0||n>indices.len()||n%3!=0||!error.is_finite()||error<0.0||error>tolerance+1e-6{return Err("simplifier failed".into());}
        worst=worst.max(error);reduced.truncate(n);
        let mut compact=Vec::new();let mut map=vec![u32::MAX;positions.len()];let mut corners=Vec::with_capacity(n);
        for i in reduced{
            let i=i as usize;
            if i>=positions.len(){return Err("invalid optimized index".into());}
            if map[i]==u32::MAX{map[i]=compact.len() as u32;compact.push(positions[i]);}
            corners.push(Corner::at(map[i]));
        }
        for tri in corners.chunks_exact(3){
            let p=[compact[tri[0].position as usize],compact[tri[1].position as usize],compact[tri[2].position as usize]];
            if cm::face_normal(p).is_none(){return Err("degenerate optimized triangle".into());}
        }
        m.positions=compact;m.parts=vec![Part{corners,..Part::default()}];
    }
    scene.validate().map_err(|e|e.to_string())?;
    let (after,_,_)=stats(&scene)?;
    if after>before{return Err("triangle count increased".into());}
    let data=encode(&scene,output,&l)?;
    Ok((data,[before as u32,after as u32,(worst as f64*1_000_000.0).ceil() as u32]))
}
/// # Safety
/// Caller provides valid disjoint buffers and a synchronous trusted optimizer.
#[unsafe(no_mangle)]
pub unsafe extern "C" fn niko_craft_mesh_optimize(input:*const u8,len:usize,output:*mut u8,capacity:usize,from:u32,to:u32,keep:u32,ppm:u32,lock:u32,reduce:Option<Reduce>,report:*mut u32)->i32{
    if input.is_null()||output.is_null()||report.is_null()||len>INPUT||capacity>OUTPUT{return -1;}
    let Some(reduce)=reduce else{return -1;};
    let b=unsafe{std::slice::from_raw_parts(input,len)};
    match optimize(b,from,to,keep,ppm,lock,reduce){
        Ok((out,stats)) if out.len()<=capacity=>{unsafe{std::ptr::copy_nonoverlapping(out.as_ptr(),output,out.len());std::ptr::copy_nonoverlapping(stats.as_ptr(),report,3);};out.len() as i32},
        _=>-1
    }
}
