/* The app's speech model read by ONNX Runtime's C API on Android's own ARM system files (try.sh):
 * read <model> <features folder> <first> <last> reads <folder>/00.bin…: int32 columns, int32 length,
 * then 80 rows of floats (core's Mel), and prints the likeliest symbol of each frame. */
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <pthread.h>
#include <time.h>
#include "onnxruntime_c_api.h"
static const OrtApi* a; static char* dir; static int first,last;
static double now(){struct timespec t;clock_gettime(CLOCK_MONOTONIC,&t);return t.tv_sec+t.tv_nsec/1e9;}
static void ok(OrtStatus* s,const char*w){ if(s){printf("%s: %s\n",w,a->GetErrorMessage(s));exit(2);} printf("%s ok %.1fs\n",w,now()); fflush(stdout);}
static void* go(void* path){
  a=OrtGetApiBase()->GetApi(ORT_API_VERSION); printf("ORT %s\n",OrtGetApiBase()->GetVersionString()); fflush(stdout);
  OrtEnv* env; ok(a->CreateEnv(ORT_LOGGING_LEVEL_WARNING,"t",&env),"env");
  OrtSessionOptions* o; ok(a->CreateSessionOptions(&o),"options"); a->SetIntraOpNumThreads(o,2);
  a->AddSessionConfigEntry(o,"session.intra_op.allow_spinning","0");
  OrtSession* s; ok(a->CreateSession(env,path,o,&s),"session");
  OrtMemoryInfo* m; ok(a->CreateCpuMemoryInfo(OrtArenaAllocator,OrtMemTypeDefault,&m),"mem");
  OrtAllocator* al; a->GetAllocatorWithDefaultOptions(&al); char *n0,*n1; a->SessionGetOutputName(s,0,al,&n0); a->SessionGetOutputName(s,1,al,&n1);
  const char* in[2]={"features","lengths"}; const char* out[2]={n0,n1};
  for(int q=first;q<last;q++){ char p[300]; snprintf(p,300,"%s/%02d.bin",dir,q); FILE* f=fopen(p,"rb"); int h[2]; fread(h,4,2,f); float* x=malloc(80*h[0]*4); fread(x,4,80*h[0],f); fclose(f);
    int64_t sh[3]={1,80,h[0]}, one[1]={1}, len[1]={h[1]}; OrtValue *v[2]={0},*r[2]={0};
    a->CreateTensorWithDataAsOrtValue(m,x,80*h[0]*4,sh,3,ONNX_TENSOR_ELEMENT_DATA_TYPE_FLOAT,&v[0]); a->CreateTensorWithDataAsOrtValue(m,len,8,one,1,ONNX_TENSOR_ELEMENT_DATA_TYPE_INT64,&v[1]);
    ok(a->Run(s,NULL,in,(const OrtValue*const*)v,2,out,2,r),"run");
    float* y; int64_t* n; a->GetTensorMutableData(r[0],(void**)&y); a->GetTensorMutableData(r[1],(void**)&n);
    OrtTensorTypeAndShapeInfo* ti; a->GetTensorTypeAndShape(r[0],&ti); int64_t d[3]; a->GetDimensions(ti,d,3);
    printf("IDS %d:",q); for(int i=0;i<n[0];i++){int b=0; for(int j=1;j<d[2];j++) if(y[i*d[2]+j]>y[i*d[2]+b]) b=j; printf(" %d",b);} printf("\n"); fflush(stdout); }
  FILE* g=fopen("/proc/self/status","r"); char l[200]; while(fgets(l,200,g)) if(!strncmp(l,"VmHWM",5)) printf("%s",l); printf("DONE\n"); fflush(stdout); return 0;
}
int main(int c,char**v){ dir=v[2]; first=atoi(v[3]); last=atoi(v[4]); pthread_t t; pthread_create(&t,0,go,v[1]); pthread_join(t,0); return 0; }
