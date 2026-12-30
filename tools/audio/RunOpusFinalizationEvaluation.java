import java.io.*;
import java.nio.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.TimeUnit;
import javax.sound.sampled.*;
import com.dmc.stickersfaciles.feature.editor.audio.SoundContainer;
import kotlin.Unit;
import kotlin.jvm.functions.Function0;

/** Explicit offline host evaluation using only the project's own synthetic tone and existing Opus tools. */
class RunOpusFinalizationEvaluation {
    static final Path output=Path.of("app/build/phase6c3-opus-close");
    static final List<String> evidence=new ArrayList<>();
    static void check(boolean value,String label) { if(!value) throw new IllegalStateException(label); }
    static int crc(byte[] page) {
        int result=0;
        for(byte b:page) {
            result^=(b&255)<<24;
            for(int i=0;i<8;i++) result=result<0?(result<<1)^0x04c11db7:result<<1;
        }
        return result;
    }
    static List<byte[]> pages(byte[] input) {
        List<byte[]> result=new ArrayList<>();
        for(int at=0;at<input.length;) {
            check(input.length-at>=27,"header");
            int count=input[at+26]&255, length=27+count;
            check(input.length-at>=length,"lacing");
            for(int i=0;i<count;i++) length+=input[at+27+i]&255;
            check(input.length-at>=length,"body");
            result.add(Arrays.copyOfRange(input,at,at+length));at+=length;
        }
        return result;
    }
    static byte[] payload(byte[] page) { return Arrays.copyOfRange(page,27+(page[26]&255),page.length); }
    static void run(Path executable,String... arguments)throws Exception {
        List<String> command=new ArrayList<>();command.add(executable.toAbsolutePath().toString());command.addAll(List.of(arguments));
        Path log=output.resolve("host-"+evidence.size()+".log");
        Process process=new ProcessBuilder(command).redirectErrorStream(true).redirectOutput(log.toFile()).start();
        if(!process.waitFor(30,TimeUnit.SECONDS)) { process.destroyForcibly();throw new IOException("Host timeout"); }
        evidence.add(executable.getFileName()+" exit="+process.exitValue());
        check(process.exitValue()==0,"Independent tool failed");
    }
    public static void main(String[] args)throws Exception {
        Files.createDirectories(output);
        evidence.add("phase=6C.3 date="+java.time.Instant.now());
        evidence.add("scope=HOST_REAL_OPUS_PAYLOAD_WITH_SYNTHETIC_MISSING_EOS; Android/WhatsApp NOT_EXECUTED");
        try {
            Path root=Path.of("app/build/phase6a-audio");
            Path source=root.resolve("own-tone.opus");
            check(Files.isRegularFile(source),"Existing own tone required; no download");
            Map<String,Path> tools=new HashMap<>();
            try(var files=Files.walk(root.resolve("official-tools"),5)) {
                files.filter(Files::isRegularFile).forEach(p->{
                    String name=p.getFileName().toString().toLowerCase(Locale.ROOT);
                    if(name.equals("opusinfo.exe")||name.equals("opusdec.exe")) tools.put(name,p);
                });
            }
            check(tools.size()==2,"Existing official host tools required; no download");
            byte[] original=Files.readAllBytes(source);
            List<byte[]> originalPages=pages(original);
            Path nativeLike=output.resolve("own-missing-eos.opus");
            ByteArrayOutputStream synthetic=new ByteArrayOutputStream();
            for(byte[] page:originalPages) {
                byte[] copy=page.clone();
                copy[5]&=~4;
                Arrays.fill(copy,22,26,(byte)0);
                ByteBuffer.wrap(copy,22,4).order(ByteOrder.LITTLE_ENDIAN).putInt(crc(copy));
                synthetic.write(copy);
            }
            Files.write(nativeLike,synthetic.toByteArray());
            try { SoundContainer.INSTANCE.opus(nativeLike.toFile());throw new IllegalStateException("Missing EOS accepted"); }
            catch(SoundContainer.OpusFailure expected) { check(expected.getCheck()==SoundContainer.OpusCheck.EOS,"EOS diagnosis"); }
            var method=Arrays.stream(SoundContainer.class.getDeclaredMethods())
                .filter(m->m.getName().startsWith("finishNativeOpus")&&m.getParameterCount()==3).findFirst().orElseThrow();
            Function0<Unit> checkpoint=()->Unit.INSTANCE;
            method.invoke(SoundContainer.INSTANCE,nativeLike.toFile(),48000L,checkpoint);
            var parsed=SoundContainer.INSTANCE.opus(nativeLike.toFile());
            check(parsed.getDurationUs()==1_000_000L,"Exact one-second duration");
            List<byte[]> finalPages=pages(Files.readAllBytes(nativeLike));
            check(finalPages.size()==originalPages.size(),"Page count");
            for(int i=0;i<originalPages.size();i++) check(Arrays.equals(payload(originalPages.get(i)),payload(finalPages.get(i))),"Payload unchanged");
            Path before=output.resolve("before.wav"),after=output.resolve("after.wav");
            run(tools.get("opusinfo.exe"),source.toAbsolutePath().toString());
            run(tools.get("opusinfo.exe"),nativeLike.toAbsolutePath().toString());
            run(tools.get("opusdec.exe"),"--rate","48000",source.toAbsolutePath().toString(),before.toAbsolutePath().toString());
            run(tools.get("opusdec.exe"),"--rate","48000",nativeLike.toAbsolutePath().toString(),after.toAbsolutePath().toString());
            try(AudioInputStream a=AudioSystem.getAudioInputStream(before.toFile());AudioInputStream b=AudioSystem.getAudioInputStream(after.toFile())) {
                byte[] pcm=a.readAllBytes();
                check(Arrays.equals(pcm,b.readAllBytes()),"Independent decoded PCM identical");
                check(pcm.length==48000*2&&a.getFormat().getChannels()==1,"48000 mono samples");
                evidence.add("INDEPENDENT_PCM_IDENTICAL samples=48000 channels=1 rate=48000");
            }
            check(Arrays.equals(original,Files.readAllBytes(source)),"Own source intact");
            evidence.add("payloads_unchanged=true durationUs="+parsed.getDurationUs()+" packets="+parsed.getPackets());
            evidence.add("RESULT=HOST_FINALIZATION_INSPECT_DECODE_PASSED");
        } catch(Exception error) {
            evidence.add("RESULT=BLOCKED_OR_FAILED class="+error.getClass().getSimpleName());
            throw error;
        } finally {
            Files.writeString(Path.of("tools/audio/phase-6c3-opus-finalization.txt"),String.join("\n",evidence)+"\n");
        }
    }
}
