import com.dmc.stickersfaciles.feature.editor.animation.AnimatedWebp;
import java.io.*;
import java.net.*;
import java.net.http.*;
import java.nio.file.*;
import java.security.MessageDigest;
import java.time.Duration;
import java.awt.image.BufferedImage;
import java.util.*;
import java.util.zip.*;
import javax.imageio.*;
import javax.imageio.metadata.*;
import javax.imageio.stream.*;

/** Explicit host-only technical evaluation; no installation, device, or change to system PATH. */
public class RunAnimationEvaluation {
    static Path root=Path.of("").toAbsolutePath(), work=root.resolve("app/build/animation-evaluation");
    static String sha(byte[] b)throws Exception{return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(b));}
    static void check(boolean b,String s){if(!b)throw new IllegalStateException(s);}
    static String run(Path exe,String... args)throws Exception{
        List<String> cmd=new ArrayList<>();cmd.add(exe.toString());Collections.addAll(cmd,args);
        Process p=new ProcessBuilder(cmd).redirectErrorStream(true).start();
        String output=p.inputReader().lines().reduce("",(a,b)->a+b+"\n");
        check(p.waitFor()==0,"Tool failed: "+exe.getFileName()+" "+output);return output;
    }
    static void fetch(String url,Path file,int limit)throws Exception{
        if(Files.isRegularFile(file))return;
        var client=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(20)).followRedirects(HttpClient.Redirect.NORMAL).build();
        var response=client.send(HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(120)).GET().build(),HttpResponse.BodyHandlers.ofInputStream());
        check(response.statusCode()==200,"Download HTTP "+response.statusCode());
        Path temp=file.resolveSibling(file.getFileName()+".part");
        try(var in=response.body();var out=Files.newOutputStream(temp)){
            byte[] buffer=new byte[65536];int n,total=0;
            while((n=in.read(buffer))!=-1){total+=n;check(total<=limit,"Download too large");out.write(buffer,0,n);}
        }Files.move(temp,file,StandardCopyOption.REPLACE_EXISTING);
    }
    static Path tool(String name)throws Exception{
        try(var paths=Files.walk(work.resolve("tools"))){return paths.filter(p->p.getFileName().toString().equals(name+".exe")).findFirst().orElseThrow();}
    }
    public static void main(String[] args)throws Exception{
        check(System.getProperty("os.name").startsWith("Windows"),"This evaluator expects official Windows-x64 tools; Android builds do not require it.");
        Files.createDirectories(work);Path archive=work.resolve("libwebp-1.6.0-windows-x64.zip");
        String source="https://storage.googleapis.com/downloads.webmproject.org/releases/webp/libwebp-1.6.0-windows-x64.zip";
        fetch(source,archive,64*1024*1024);
        check(sha(Files.readAllBytes(archive)).equals("48886f506b21f62e4661f0f4cbfca19800897c385128e8902542d29a950c93f1"),"Official archive integrity changed");
        Path tools=work.resolve("tools");Files.createDirectories(tools);
        try(ZipInputStream zip=new ZipInputStream(Files.newInputStream(archive))){
            ZipEntry entry;
            while((entry=zip.getNextEntry())!=null){
                Path target=tools.resolve(entry.getName()).normalize();check(target.startsWith(tools),"Unsafe zip");
                if(entry.isDirectory())Files.createDirectories(target);else{
                    Files.createDirectories(target.getParent());
                    try(var out=Files.newOutputStream(target)){byte[] buffer=new byte[65536];int n,total=0;
                        while((n=zip.read(buffer))!=-1){total+=n;check(total<64*1024*1024,"Oversized zip entry");out.write(buffer,0,n);}}
                }
            }
        }
        Path cwebp=tool("cwebp"),dwebp=tool("dwebp"),mux=tool("webpmux");
        var images=new ArrayList<BufferedImage>();var stills=new ArrayList<byte[]>();
        for(int frame=0;frame<3;frame++){
            var image=new BufferedImage(64,64,BufferedImage.TYPE_INT_ARGB);
            for(int y=8;y<56;y++)for(int x=8+frame*8;x<32+frame*8;x++)
                image.setRGB(x,y,((x+y)%5==0?0x80000000:0xff000000)|((frame==0?255:20)<<16)|((frame==1?255:20)<<8)|(frame==2?255:20));
            images.add(image);Path png=work.resolve("frame"+frame+".png"),webp=work.resolve("frame"+frame+".webp");
            ImageIO.write(image,"PNG",png.toFile());run(cwebp,"-quiet","-lossless",png.toString(),"-o",webp.toString());
            stills.add(Files.readAllBytes(webp));
        }
        int[] delays={40,120,240};Path result=work.resolve("engine-generated.webp");
        long start=System.nanoTime();
        try(var writer=new AnimatedWebp.Writer(result.toFile(),64,64,0,1024*1024)){
            for(int i=0;i<3;i++)writer.add(stills.get(i),delays[i]);writer.finish();
        }
        var info=AnimatedWebp.inspect(result.toFile());
        check(info.width==64 && info.height==64 && info.frames.size()==3 && info.durationMs()==400 && info.alpha && info.loopCount==0,"Engine facts mismatch");
        String independent=run(mux,"-info",result.toString());
        check(independent.contains("Number of frames: 3"),"Independent frame count mismatch: "+independent);
        for(int i=0;i<3;i++){
            Path extracted=work.resolve("extracted"+i+".webp"),png=work.resolve("decoded"+i+".png");
            run(mux,"-get","frame",Integer.toString(i+1),result.toString(),"-o",extracted.toString());
            run(dwebp,"-quiet",extracted.toString(),"-o",png.toString());
            var decoded=ImageIO.read(png.toFile());
            check(decoded.getWidth()==64 && decoded.getHeight()==64 && decoded.getRGB(0,0)>>>24==0,"Decode/alpha mismatch");
            for(int y=0;y<64;y++)for(int x=0;x<64;x++){
                int expected=images.get(i).getRGB(x,y),actual=decoded.getRGB(x,y);
                if(expected>>>24==0)check(actual>>>24==0,"Lost transparency");
                else check(expected==actual,"Lossless pixel mismatch");
            }
            check(info.frames.get(i).durationMs==delays[i],"Timing mismatch");
        }
        Path gif=work.resolve("synthetic.gif");
        ImageWriter gifWriter=ImageIO.getImageWritersByFormatName("gif").next();
        try(ImageOutputStream output=ImageIO.createImageOutputStream(gif.toFile())){
            gifWriter.setOutput(output);gifWriter.prepareWriteSequence(null);
            for(int i=0;i<3;i++){
                IIOMetadata metadata=gifWriter.getDefaultImageMetadata(ImageTypeSpecifier.createFromRenderedImage(images.get(i)),null);
                var tree=(IIOMetadataNode)metadata.getAsTree("javax_imageio_gif_image_1.0");
                var control=(IIOMetadataNode)tree.getElementsByTagName("GraphicControlExtension").item(0);
                control.setAttribute("disposalMethod","restoreToBackgroundColor");control.setAttribute("delayTime",Integer.toString(delays[i]/10));
                metadata.setFromTree("javax_imageio_gif_image_1.0",tree);
                gifWriter.writeToSequence(new IIOImage(images.get(i),null,metadata),null);
            }
            gifWriter.endWriteSequence();
        }finally{gifWriter.dispose();}
        // Confirm independent GIF decode really has multiple images, not an extension-only fake.
        try(ImageInputStream input=ImageIO.createImageInputStream(gif.toFile())){
            ImageReader reader=ImageIO.getImageReadersByFormatName("gif").next();
            try{reader.setInput(input);check(reader.getNumImages(true)==3,"GIF count mismatch");for(int i=0;i<3;i++)check(reader.read(i)!=null,"GIF decode failed");}finally{reader.dispose();}
        }
        Path evidence=root.resolve("tools/animation/recovery-host-evidence.txt");Files.createDirectories(evidence.getParent());
        String text="libwebp.version=1.6.0\nsource="+source+"\narchive.bytes="+Files.size(archive)+"\narchive.sha256="+sha(Files.readAllBytes(archive))+
            "\nengine=actual AnimatedWebp.Writer compiled from app/main\nwebp.bytes="+Files.size(result)+"\nwebp.sha256="+sha(Files.readAllBytes(result))+
            "\nframes=3\ndurations.ms=40,120,240\nduration.ms=400\nalpha=verified pixel-by-pixel via webpmux+dwebp+ImageIO\n"+
            "host.mux_and_validation.ms="+((System.nanoTime()-start)/1000000)+"\ngif.frames=3 independently decoded by ImageIO\n"+
            "gif.sha256="+sha(Files.readAllBytes(gif))+"\nandroid.decoding_encoding=NOT_EXECUTED\n"+independent+
            "\nGIF_BASE64="+Base64.getEncoder().encodeToString(Files.readAllBytes(gif))+"\nWEBP_BASE64="+Base64.getEncoder().encodeToString(Files.readAllBytes(result))+"\n";
        Files.writeString(evidence,text);
        System.out.println(text.substring(0,text.indexOf("GIF_BASE64")));
    }
}
