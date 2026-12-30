import java.io.*;
import java.net.*;
import java.net.http.*;
import java.nio.*;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.*;

/** Build-time validation/staging only. Android never downloads a model. */
public class PrepareDebugModel {
    static final String SHA="558136589a47e97f53944ac3f65ba56f4efb5f6bae8e92b573e7c463d20fdb58";
    static final long SIZE=4575464;
    final ByteBuffer b;
    PrepareDebugModel(byte[] bytes) { b=ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN); }
    int field(int table,int n) {
        int vt=table-b.getInt(table), at=vt+4+n*2;
        if(at >= vt+(b.getShort(vt)&65535)) return 0;
        int off=b.getShort(at)&65535; return off==0?0:table+off;
    }
    int target(int at) { return at+b.getInt(at); }
    int vec(int table,int f) { int at=field(table,f); return at==0?0:target(at); }
    int count(int table,int f) { int v=vec(table,f); return v==0?0:b.getInt(v); }
    int item(int table,int f,int n) { int p=vec(table,f)+4+n*4; return target(p); }
    int integer(int table,int f,int fallback) { int p=field(table,f); return p==0?fallback:b.getInt(p); }
    String str(int table,int f) {
        int p=field(table,f); if(p==0)return "";
        int s=target(p), len=b.getInt(s); byte[] a=new byte[len];
        ByteBuffer copy=b.duplicate(); copy.position(s+4); copy.get(a); return new String(a,StandardCharsets.UTF_8);
    }
    int[] ints(int table,int f) { int v=vec(table,f); if(v==0)return new int[0]; int[] a=new int[b.getInt(v)];
        for(int i=0;i<a.length;i++)a[i]=b.getInt(v+4+i*4);return a; }
    int tensor(int graph,int index) { return item(graph,0,index); }
    void floatTensor(int graph,int index,int elements) {
        int t=tensor(graph,index), type=field(t,1); require(type==0 || b.get(type)==0,"Tensor not FLOAT32");
        int product=1;for(int d:ints(t,0)){require(d>0 && d<=100000,"Invalid tensor shape");product=Math.multiplyExact(product,d);}
        require(product==elements,"Tensor element count mismatch");
    }
    String inspect() {
        int model=b.getInt(0);require(integer(model,0,0)==3,"Model schema not v3");
        require(count(model,2)==1,"Expected one subgraph");
        int graph=item(model,2,0);int[] in=ints(graph,1),out=ints(graph,2);
        require(in.length==1 && out.length==7,"Unexpected model IO");
        require(Arrays.equals(ints(tensor(graph,in[0]),0),new int[]{1,320,320,3}),"Expected NHWC input");
        floatTensor(graph,in[0],320*320*3);
        for(int t:out)floatTensor(graph,t,320*320);
        Set<String> operators=new TreeSet<>();
        for(int i=0;i<count(model,1);i++){
            int op=item(model,1,i),old=field(op,0);
            int code=integer(op,3,old==0?0:(b.get(old)&255));
            require(code!=32 && str(op,1).isEmpty(),"Custom/Flex operator is not permitted");
            require(code>=0 && code<=205,"Unknown builtin");
            operators.add(code+":"+integer(op,2,1));
        }
        require(count(model,7)==1,"Expected one signature");
        int sig=item(model,7,0);require(str(sig,2).equals("serving_default"),"Missing serving_default");
        require(integer(sig,3,0)==0 && count(sig,0)==1 && count(sig,1)==7,"Invalid signature");
        int fused=-1, tensor=-1;StringJoiner names=new StringJoiner(",");
        for(int i=0;i<count(sig,1);i++){int map=item(sig,1,i);names.add(str(map,0));
            if(str(map,0).equals("1959")){fused=i;tensor=integer(map,1,-1);}}
        require(fused>=0,"Missing fused mask 1959");
        int graphFused=-1;for(int i=0;i<out.length;i++)if(out[i]==tensor)graphFused=i;
        require(graphFused>=0,"Fused output not present");
        return "model.sha256="+SHA+"\nmodel.bytes="+SIZE+"\nmodel.schema=3\ninput.shape=1,320,320,3\n"+
            "output.shape="+Arrays.toString(ints(tensor(graph,tensor),0))+"\noutput.elements=102400\n"+
            "signature=serving_default\nsignature.outputs="+names+"\nfused.signature.index="+fused+
            "\nfused.graph.index="+graphFused+"\nbuiltin_codes_and_versions="+operators+"\ncustom_ops=0\n";
    }
    public static void main(String[] args)throws Exception{
        Path root=Path.of("").toAbsolutePath();require(Files.isRegularFile(root.resolve("app/build.gradle.kts")),"Run at project root");
        Path cache=root.resolve("app/build/phase4b-evaluation/candidate/u2netp.tflite");
        if(!Files.isRegularFile(cache)||!hash(Files.readAllBytes(cache)).equals(SHA))
            fetch("https://huggingface.co/wasi-master/u2netp-tflite/resolve/main/u2netp.tflite",cache,8000000);
        byte[] bytes=Files.readAllBytes(cache);
        require(bytes.length==SIZE && hash(bytes).equals(SHA),"Model integrity mismatch");
        require(bytes[4]==84 && bytes[5]==70 && bytes[6]==76 && bytes[7]==51,"Missing TFL3");
        String manifest=new PrepareDebugModel(bytes).inspect();
        Path target=root.resolve("app/build/generated/segmentationAssets/segmentation");Files.createDirectories(target);
        Files.copy(cache,target.resolve("u2netp.tflite"),StandardCopyOption.REPLACE_EXISTING);
        Files.writeString(target.resolve("model.properties"),manifest);
        Path license=target.resolve("LICENSE-U2NETP.txt");
        Path previousLicense=root.resolve("app/build/generated/debugSegmentationAssets/segmentation/LICENSE-U2NETP.txt");
        if(!Files.isRegularFile(license) && Files.isRegularFile(previousLicense)) Files.copy(previousLicense,license);
        if(!Files.isRegularFile(license))fetch("https://www.apache.org/licenses/LICENSE-2.0.txt",license,32768);
        String terms=Files.readString(license);require(terms.contains("Apache License")&&terms.contains("Version 2.0"),"Invalid model license");
        Path evidence=root.resolve("tools/segmentation/debug-model-evidence.txt");
        if(Files.exists(evidence))require(Files.readString(evidence).replace("\r\n","\n").equals(manifest),"Preserve prior model evidence");
        else Files.writeString(evidence,manifest);
        System.out.println(manifest);
    }
    static void fetch(String url,Path to,int limit)throws Exception{
        Files.createDirectories(to.getParent());Path part=to.resolveSibling(to.getFileName()+".part");
        var client=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(20)).followRedirects(HttpClient.Redirect.NORMAL).build();
        var response=client.send(HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(90)).GET().build(),HttpResponse.BodyHandlers.ofInputStream());
        try(InputStream in=response.body();OutputStream out=Files.newOutputStream(part)){
            require(response.statusCode()==200,"Download HTTP "+response.statusCode());
            byte[] buf=new byte[65536];int n,total=0;while((n=in.read(buf))!=-1){total+=n;require(total<=limit,"Oversized artifact");out.write(buf,0,n);}
        }Files.move(part,to,StandardCopyOption.REPLACE_EXISTING);
    }
    static String hash(byte[] a)throws Exception{return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(a));}
    static void require(boolean b,String message){if(!b)throw new IllegalArgumentException(message);}
}
