import com.dmc.stickersfaciles.feature.editor.animation.AnimatedWebp;
import java.awt.Color;
import java.awt.image.BufferedImage;
import java.nio.file.*;
import java.security.MessageDigest;
import java.util.*;
import javax.imageio.ImageIO;

/** Bounded synthetic host evaluation of the real RIFF writer, not Android codecs or WhatsApp. No downloads. */
public class RunExportEvaluation {
    static Path root=Path.of("").toAbsolutePath();
    static Path work=root.resolve("app/build/export-evaluation");
    static Path bin=root.resolve("app/build/animation-evaluation/tools/libwebp-1.6.0-windows-x64/bin");
    static String sha(byte[] bytes)throws Exception { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes)); }
    static void check(boolean value,String message) { if(!value) throw new IllegalStateException(message); }
    static String run(String tool,String... args)throws Exception {
        var command=new ArrayList<String>();command.add(bin.resolve(tool+".exe").toString());Collections.addAll(command,args);
        var process=new ProcessBuilder(command).redirectErrorStream(true).start();
        String output=new String(process.getInputStream().readAllBytes(),java.nio.charset.StandardCharsets.UTF_8);
        check(process.waitFor()==0,"Independent tool rejected synthetic fixture: "+tool);return output;
    }
    public static void main(String[] args)throws Exception {
        var archive=root.resolve("app/build/animation-evaluation/libwebp-1.6.0-windows-x64.zip");
        check(Files.isRegularFile(archive),"Previous verified libwebp tools not available; no download attempted");
        check(sha(Files.readAllBytes(archive)).equals("48886f506b21f62e4661f0f4cbfca19800897c385128e8902542d29a950c93f1"),"Tool archive integrity");
        Files.createDirectories(work);
        var evidence=new ArrayList<String>(List.of("phase=6C.3","date=2026-12-15","fixtures=synthetic own graphics; no personal media",
            "libwebp=1.6.0; archive SHA256 verified; existing tools; no download",
            "writer=actual main AnimatedWebp.Writer", "android.encoding_decoding=NOT_EXECUTED","whatsapp.acceptance=NOT_TESTED"));
        int[] durations={8,120,272};
        for(int member=0;member<3;member++) {
            var stills=new ArrayList<byte[]>();
            for(int frame=0;frame<3;frame++) {
                var image=new BufferedImage(512,512,BufferedImage.TYPE_INT_ARGB);
                var graphics=image.createGraphics();
                try { graphics.setColor(new Color(60+member*70,40+frame*70,120));graphics.fillRect(8+frame*20,8,420,496); }
                finally { graphics.dispose(); }
                Path png=work.resolve("m"+member+"f"+frame+".png"),webp=work.resolve("m"+member+"f"+frame+".webp");
                ImageIO.write(image,"PNG",png.toFile());
                if(member==1) run("cwebp","-quiet","-q","70",png.toString(),"-o",webp.toString());
                else run("cwebp","-quiet","-lossless",png.toString(),"-o",webp.toString());
                stills.add(Files.readAllBytes(webp));
            }
            Path target=work.resolve("member"+member+".webp");
            try(var writer=new AnimatedWebp.Writer(target.toFile(),512,512,0,512000)) {
                for(int f=0;f<3;f++) writer.add(stills.get(f),durations[f]);writer.finish();
            }
            var info=AnimatedWebp.inspect(target.toFile());
            check(info.frames.size()==3 && info.width==512 && info.height==512 && info.alpha && info.loopCount==0 && info.durationMs()==400,"Profile facts");
            check(Files.size(target)<=512000,"Animated byte limit");
            String mux=run("webpmux","-info",target.toString());
            check(mux.contains("Number of frames: 3"),"Independent frame count");
            String webpinfo=run("webpinfo",target.toString());check(webpinfo.contains("No error detected"),"webpinfo validation");
            for(int f=0;f<3;f++) {
                Path extracted=work.resolve("m"+member+"-extracted"+f+".webp"),decoded=work.resolve("m"+member+"-decoded"+f+".png");
                run("webpmux","-get","frame",Integer.toString(f+1),target.toString(),"-o",extracted.toString());
                run("dwebp","-quiet",extracted.toString(),"-o",decoded.toString());
                var pixels=ImageIO.read(decoded.toFile());
                check(pixels.getWidth()==512 && pixels.getHeight()==512 && pixels.getRGB(0,0)>>>24==0,"Actual frame dimensions/alpha");
                check(pixels.getRGB(100,100)>>>24==255,"Actual opaque subject");
                check(info.frames.get(f).durationMs==durations[f],"Frame timing");
            }
            evidence.add("member="+(member+1)+" bytes="+Files.size(target)+" sha256="+sha(Files.readAllBytes(target))+" canvas=512x512 frames=3 durationsMs=8,120,272 loops=0 alpha=independently_decoded; webpinfo=PASS");
        }
        var icon=new BufferedImage(96,96,BufferedImage.TYPE_INT_ARGB);
        var graphics=icon.createGraphics();
        try { graphics.setColor(Color.BLUE);graphics.fillOval(4,4,88,88); } finally { graphics.dispose(); }
        Path iconFile=work.resolve("icon.png");ImageIO.write(icon,"PNG",iconFile.toFile());
        check(ImageIO.read(iconFile.toFile()).getWidth()==96 && Files.size(iconFile)<=51200,"Static icon");
        evidence.add("host.synthetic.icon=PNG 96x96; Android icon converter NOT_EXECUTED");
        String text=String.join("\n",evidence)+"\n";
        Files.writeString(root.resolve("tools/animation/phase-6c3-host-evidence.txt"),text);
        System.out.println(text);
    }
}
