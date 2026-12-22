"""Takes the system partition (ext4) out of an emulator image: lp.py <system.img> <out>. Android 10+ keeps it inside "super"."""
import struct,sys,os
img,out=sys.argv[1],sys.argv[2]
f=open(img,'rb'); f.seek(0,2); size=f.tell()
def find_super():
    f.seek(512); h=f.read(92)
    if h[:8]!=b'EFI PART': return 0
    lba,n,es=struct.unpack('<QII',h[72:88])
    for i in range(n):
        f.seek(lba*512+i*es); e=f.read(es)
        first,last=struct.unpack('<QQ',e[32:48]); name=e[56:128].decode('utf-16le').strip('\0')
        if first: print('gpt',name,first*512,(last-first+1)*512)
        if name=='super': return first*512
    return 0
base=find_super()
f.seek(base+4096); g=f.read(4096); magic=struct.unpack('<I',g[:4])[0]; print('geometry',hex(magic))
f.seek(base+4096*3); h=f.read(256); m,maj,minr,hs=struct.unpack('<IHHI',h[:12]); print('lp',hex(m),maj,minr,hs)
ts=struct.unpack('<I',h[44:48])[0]
def desc(o): return struct.unpack('<III',h[o:o+12])
parts,ext=desc(80),desc(92)
f.seek(base+4096*3+hs); t=f.read(ts)
for i in range(parts[1]):
    p=t[parts[0]+i*parts[2]:][:parts[2]]; name=p[:36].rstrip(b'\0').decode(); attr,first,num,grp=struct.unpack('<IIII',p[36:52])
    tot=0; ex=[]
    for k in range(first,first+num):
        e=t[ext[0]+k*ext[2]:][:ext[2]]; ns,ty,data,src=struct.unpack('<QIQI',e[:24]); ex.append((ns*512,ty,data*512)); tot+=ns*512
    print(name,tot,ex[:3])
    if name.startswith('system') and 'ext' not in name:
        with open(out,'wb') as o:
            for ln,ty,off in ex:
                f.seek(base+off); left=ln
                while left:
                    b=f.read(min(left,1<<24)); 
                    if not b: break
                    o.write(b); left-=len(b)
