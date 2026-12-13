import java.io.*;
import java.net.URI;
import java.net.http.*;
import java.nio.*;
import java.nio.file.*;
import java.security.*;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.TimeUnit;
import java.util.zip.*;
import javax.sound.sampled.*;
import com.dmc.stickersfaciles.feature.editor.audio.SoundContainer;

/** Explicit host-only technical evidence. Downloads official tools to build/, never Android dependencies. */
class RunAudioEvaluation {
    static Path root = Path.of("app/build/phase6a-audio");
    static List<String> evidence = new ArrayList<>();
    static String hash(Path file) throws Exception {
        MessageDigest d=MessageDigest.getInstance("SHA-256");
        try(InputStream in=Files.newInputStream(file)){byte[] b=new byte[32768];int n;while((n=in.read(b))>=0)d.update(b,0,n);}
        return HexFormat.of().formatHex(d.digest());
    }
    static void check(boolean condition,String reason) { if(!condition)throw new IllegalStateException(reason); }
    static String run(Path exe,String... args)throws Exception {
        List<String> command=new ArrayList<>();command.add(exe.toAbsolutePath().toString());command.addAll(List.of(args));
        Path log=root.resolve(exe.getFileName()+".log");
        Process p=new ProcessBuilder(command).redirectErrorStream(true).redirectOutput(log.toFile()).start();
        if(!p.waitFor(45,TimeUnit.SECONDS)){p.destroyForcibly();throw new IOException("Host tool timed out");}
        String text=Files.readString(log);
        evidence.add(exe.getFileName()+" exit="+p.exitValue()+" output="+text.replace("\r","").replace("\n"," | "));
        check(p.exitValue()==0,"Host tool failed: "+exe);return text;
    }
    static void wav(Path file)throws Exception {
        int samples=48000;
        ByteBuffer b=ByteBuffer.allocate(44+samples*2).order(ByteOrder.LITTLE_ENDIAN);
        b.put("RIFF".getBytes()).putInt(36+samples*2).put("WAVEfmt ".getBytes()).putInt(16).putShort((short)1).putShort((short)1)
            .putInt(48000).putInt(96000).putShort((short)2).putShort((short)16).put("data".getBytes()).putInt(samples*2);
        for(int i=0;i<samples;i++){double envelope=Math.min(1.0,Math.min(i/480.0,(samples-i)/480.0));b.putShort((short)(Math.sin(i*2*Math.PI*440/48000)*9000*envelope));}
        Files.write(file,b.array());
    }
    public static void main(String[] args)throws Exception {
        Files.createDirectories(root);
        evidence.add("phase=6A date="+java.time.Instant.now()+" host.java="+System.getProperty("java.version"));
        evidence.add("scope=REAL_HOST_OPUS_ONLY; Android MediaCodec/MediaMuxer/recording/playback/provider/client NOT_EXECUTED");
        evidence.add("source=https://opus-codec.org/downloads/ -> official Windows tools; host-only BSD/Xiph notices retained in extracted archive");
        try {
            Path zip=root.resolve("opus-tools-0.2-opus-1.3.zip");
            String url="https://archive.mozilla.org/pub/opus/win32/opus-tools-0.2-opus-1.3.zip";
            if(!Files.exists(zip)){
                HttpClient client=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(15)).followRedirects(HttpClient.Redirect.NORMAL).build();
                HttpResponse<InputStream> response=client.send(HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(45)).GET().build(),HttpResponse.BodyHandlers.ofInputStream());
                check(response.statusCode()==200,"Download HTTP "+response.statusCode());
                try(InputStream input=response.body();OutputStream output=Files.newOutputStream(zip)){
                    byte[] block=new byte[32768];long total=0;int n;
                    while((n=input.read(block))>=0){total+=n;check(total<16*1024*1024,"Host archive too large");output.write(block,0,n);}
                }catch(Exception e){Files.deleteIfExists(zip);throw e;}
            }
            // Recorded from the official HTTPS archive during the initial successful 6A run.
            check(hash(zip).equals("a1ae3c806adee9b008348166251f938dd7774ba6987d392187202b11d1152e90"),"Host archive checksum changed");
            evidence.add("ARCHIVE url="+url+" bytes="+Files.size(zip)+" sha256="+hash(zip));
            Path tools=root.resolve("official-tools");Files.createDirectories(tools);
            try(ZipInputStream input=new ZipInputStream(Files.newInputStream(zip))){
                ZipEntry entry;long total=0;
                while((entry=input.getNextEntry())!=null){
                    Path target=tools.resolve(entry.getName().replace('\\','/')).normalize();
                    check(target.startsWith(tools)&&!entry.getName().contains(".."),"Unsafe archive entry");
                    if(entry.isDirectory()){Files.createDirectories(target);continue;}
                    Files.createDirectories(target.getParent());
                    try(OutputStream output=Files.newOutputStream(target)){
                        byte[] block=new byte[16384];int n;
                        while((n=input.read(block))>=0){total+=n;check(total<64*1024*1024,"Expanded archive too large");output.write(block,0,n);}
                    }
                }
            }
            Map<String,Path> programs=new HashMap<>();
            try(var walk=Files.walk(tools)){
                walk.filter(Files::isRegularFile).forEach(p->{
                    String name=p.getFileName().toString().toLowerCase(Locale.ROOT);
                    if(List.of("opusenc.exe","opusdec.exe","opusinfo.exe").contains(name))programs.put(name,p);
                });
            }
            check(programs.size()==3,"Official utilities missing");
            for(Path p:programs.values())evidence.add("HOST_BINARY "+p.getFileName()+" sha256="+hash(p)+" bytes="+Files.size(p));
            Path wav=root.resolve("own-tone.wav").toAbsolutePath(),opus=root.resolve("own-tone.opus").toAbsolutePath(),decoded=root.resolve("decoded-tone.wav").toAbsolutePath();
            wav(wav);String original=hash(wav);
            run(programs.get("opusenc.exe"),"--bitrate","32","--downmix-mono","--discard-comments","--discard-pictures",wav.toString(),opus.toString());
            run(programs.get("opusinfo.exe"),opus.toString());
            run(programs.get("opusdec.exe"),"--rate","48000",opus.toString(),decoded.toString());
            var parsed=SoundContainer.INSTANCE.opus(opus.toFile());
            check(parsed.getChannels()==1&&parsed.getPackets()>1&&parsed.getDurationUs()==1_000_000,"App Ogg validation failed");
            check(Files.size(opus)<=1_000_000,"Official byte limit");
            try(AudioInputStream audio=AudioSystem.getAudioInputStream(decoded.toFile())){
                AudioFormat f=audio.getFormat();
                check(f.getChannels()==1&&f.getSampleRate()==48000&&f.getSampleSizeInBits()==16,"Unexpected decoded PCM");
                byte[] bytes=audio.readAllBytes();check(Math.abs(bytes.length/2-48000)<=1,"Decoded duration");
                int peak=0;long sum=0;ByteBuffer pcm=ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN);
                while(pcm.remaining()>=2){int sample=pcm.getShort();peak=Math.max(peak,Math.abs(sample));sum+=(long)sample*sample;}
                check(peak>4000&&sum>0,"Decoded audio is not the input tone");
                evidence.add("INDEPENDENT_DECODE frames="+bytes.length/2+" sample_rate="+f.getSampleRate()+" peak="+peak+" rms="+Math.sqrt(sum/(bytes.length/2.0)));
            }
            check(original.equals(hash(wav)),"Original changed");
            evidence.add("OPUS bytes="+Files.size(opus)+" sha256="+hash(opus)+" duration_us="+parsed.getDurationUs()+" packets="+parsed.getPackets());
            evidence.add("RESULT=HOST_ENCODE_INSPECT_DECODE_PASSED; does not verify Android codec/container output or WhatsApp");
        } catch(Exception e) {
            evidence.add("RESULT=HOST_EVALUATION_BLOCKED "+e.getClass().getSimpleName()+": "+e.getMessage());
            throw e;
        } finally {
            Files.writeString(root.resolve("evidence.txt"),String.join("\n",evidence)+"\n");
            for(String line:evidence)System.out.println(line);
        }
    }
}
