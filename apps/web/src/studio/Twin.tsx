import { useEffect, useRef, useState } from 'react'
import * as THREE from 'three'
import { connections } from './motion'
import type { Point } from './motion'

export default function Twin({points,world=false}:{points:Point[]; world?:boolean}){
  const mount=useRef<HTMLDivElement>(null)
  const group=useRef<THREE.Group|null>(null)
  const lines=useRef<THREE.LineSegments|null>(null)
  const dots=useRef<THREE.Points|null>(null)
  const drag=useRef<{x:number;y:number}|null>(null)
  const [error,setError]=useState(false)
  useEffect(()=>{
    const el=mount.current
    if(!el)return
    let renderer:THREE.WebGLRenderer
    try{renderer=new THREE.WebGLRenderer({antialias:true,alpha:true})}
    catch{setError(true);return}
    const scene=new THREE.Scene()
    const camera=new THREE.PerspectiveCamera(34,1,.01,100)
    camera.position.set(0,0,4.5)
    const body=new THREE.Group();group.current=body;scene.add(body)
    const lineMesh=new THREE.LineSegments(new THREE.BufferGeometry(),new THREE.LineBasicMaterial({color:0xb8f073}))
    const dotMesh=new THREE.Points(new THREE.BufferGeometry(),new THREE.PointsMaterial({color:0xdeffbc,size:.045}))
    lines.current=lineMesh;dots.current=dotMesh;body.add(lineMesh,dotMesh)
    const grid=new THREE.GridHelper(5,10,0x416d59,0x243c32)
    grid.position.y=-.99;scene.add(grid)
    el.appendChild(renderer.domElement)
    const obs=new ResizeObserver(()=>{
      const width=el.clientWidth,height=el.clientHeight
      if(!width||!height)return
      camera.aspect=width/height;camera.updateProjectionMatrix();renderer.setSize(width,height,false)
    })
    obs.observe(el)
    let animation=0
    const paint=()=>{renderer.render(scene,camera);animation=requestAnimationFrame(paint)}
    paint()
    return ()=>{cancelAnimationFrame(animation);obs.disconnect();lineMesh.geometry.dispose();lineMesh.material.dispose();dotMesh.geometry.dispose();dotMesh.material.dispose();grid.geometry.dispose();grid.material.dispose();renderer.dispose();renderer.domElement.remove();group.current=null;lines.current=null;dots.current=null}
  },[])
  useEffect(()=>{
    const pos=(p:Point)=>world?[p.x*1.3,-p.y*1.3+.05,-p.z*1.3]:[(p.x-.5)*2.5,(.5-p.y)*2.5,-p.z*3]
    const visible=(p:Point|undefined)=>p&&(p.visibility??1)>=.55
    const limbs=connections.filter(([a,b])=>visible(points[a])&&visible(points[b])).flatMap(([a,b])=>[...pos(points[a]),...pos(points[b])])
    lines.current?.geometry.setAttribute('position',new THREE.Float32BufferAttribute(limbs,3))
    lines.current?.geometry.computeBoundingSphere()
    dots.current?.geometry.setAttribute('position',new THREE.Float32BufferAttribute(points.filter(visible).flatMap(pos),3))
    dots.current?.geometry.computeBoundingSphere()
  },[points,world])
  return error?<p className="studio-notice">3D needs WebGL on this device. The 2D replay is available.</p>:<div className="twin-surface" aria-label="Estimated 3D motion view" tabIndex={0} ref={mount} onPointerDown={event=>{drag.current={x:event.clientX,y:event.clientY};event.currentTarget.setPointerCapture(event.pointerId)}} onPointerUp={()=>{drag.current=null}} onPointerCancel={()=>{drag.current=null}} onPointerMove={event=>{
    if(!drag.current||!group.current)return
    group.current.rotation.y+=(event.clientX-drag.current.x)*.013
    group.current.rotation.x+=(event.clientY-drag.current.y)*.013
    drag.current={x:event.clientX,y:event.clientY}
  }} onKeyDown={event=>{
    if(!group.current)return
    if(event.key==='ArrowLeft'||event.key==='ArrowRight'){
      event.preventDefault();group.current.rotation.y+=event.key==='ArrowLeft'?-.15:.15
    }
  }}/>
}
