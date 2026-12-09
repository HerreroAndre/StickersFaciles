import ai.onnxruntime.*;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.*;
import java.net.URI;
import java.net.http.*;
import java.nio.*;
import java.nio.file.*;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.*;
import javax.imageio.ImageIO;

/** Optional CPU host gate, not application code. No images or model are sent to a service. */
public class RunOnnxEvaluation {
    private static final Path ROOT = Path.of("app/build/phase4b-evaluation");
    public static void main(String[] args) throws Exception {
        Path model = ROOT.resolve("candidate/u2netp.onnx");
        String expected = "309c8469258dda742793dce0ebea8e6dd393174f89934733ecc8b14c76f4ddd8";
        if (!Files.isRegularFile(model) || !hash(model).equals(expected)) {
            Files.createDirectories(model.getParent());
            var response = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NORMAL).connectTimeout(Duration.ofSeconds(20)).build()
                .send(HttpRequest.newBuilder(URI.create("https://github.com/danielgatis/rembg/releases/download/v0.0.0/u2netp.onnx"))
                    .timeout(Duration.ofSeconds(90)).GET().build(), HttpResponse.BodyHandlers.ofByteArray());
            if (response.statusCode()!=200 || response.body().length>8_000_000) throw new IOException("Model download HTTP " + response.statusCode());
            Path temp = model.resolveSibling("u2netp.onnx.part"); Files.write(temp,response.body());
            if (!hash(temp).equals(expected)) throw new IOException("Refusing model SHA-256 mismatch");
            Files.move(temp, model, StandardCopyOption.REPLACE_EXISTING);
        }
        if (Files.size(model)!=4_574_861) throw new IOException("Model size mismatch");
        StringBuilder report = new StringBuilder("model.sha256="+hash(model)+"\nmodel.bytes="+Files.size(model)+"\nruntime=onnxruntime-java-1.23.2 CPU\nthreads=2\n");
        long loaded = System.nanoTime();
        try (OrtEnvironment env=OrtEnvironment.getEnvironment(); OrtSession.SessionOptions options=new OrtSession.SessionOptions()) {
            options.setIntraOpNumThreads(2); options.setInterOpNumThreads(1);
            try (OrtSession session=env.createSession(model.toString(),options)) {
                report.append("load.ms=").append((System.nanoTime()-loaded)/1e6).append('\n');
                if(session.getInputInfo().size()!=1 || session.getOutputInfo().size()!=7) throw new IOException("Unexpected tensor count");
                var entry=session.getInputInfo().entrySet().iterator().next();
                TensorInfo info=(TensorInfo)entry.getValue().getInfo();
                if(info.type!=OnnxJavaType.FLOAT || !Arrays.equals(info.getShape(),new long[]{1,3,320,320})) throw new IOException("Unexpected input");
                report.append("input=").append(entry.getKey()).append(' ').append(info).append('\n');
                for(var output:session.getOutputInfo().entrySet()) report.append("output=").append(output.getKey()).append(' ').append(output.getValue().getInfo()).append('\n');
                int count=0; StringBuilder rows=new StringBuilder("case\tmin\tmax\tmean\tforeground_fraction\tinfer_read_ms\tmask_sha256\n");
                try(var paths=Files.list(ROOT.resolve("corpus"))) {
                    for(Path dir:paths.sorted().toList()) {
                        if(!Files.isDirectory(dir)) continue;
                        byte[] raw=Files.readAllBytes(dir.resolve("input/input.1.raw"));
                        if(raw.length!=320*320*3*4) throw new IOException("Wrong input bytes");
                        FloatBuffer floats=ByteBuffer.wrap(raw).order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer();
                        float[] nchw=new float[320*320*3];
                        for(int i=0;i<320*320;i++) for(int c=0;c<3;c++) {
                            float value=floats.get(); if(!Float.isFinite(value)) throw new IOException("Invalid input");
                            nchw[c*320*320+i]=value;
                        }
                        long start=System.nanoTime(); float[] mask=new float[320*320];
                        try(OnnxTensor input=OnnxTensor.createTensor(env,FloatBuffer.wrap(nchw),new long[]{1,3,320,320});
                            OrtSession.Result result=session.run(Map.of(entry.getKey(),input))) {
                            OnnxTensor first=(OnnxTensor)result.get(0);
                            if(!Arrays.equals(first.getInfo().getShape(),new long[]{1,1,320,320})) throw new IOException("Unexpected fused output");
                            float[][][][] values=(float[][][][])first.getValue();
                            for(int y=0;y<320;y++) System.arraycopy(values[0][0][y],0,mask,y*320,320);
                        }
                        double elapsed=(System.nanoTime()-start)/1e6, sum=0;
                        float min=Float.POSITIVE_INFINITY,max=Float.NEGATIVE_INFINITY;
                        for(float p:mask) { if(!Float.isFinite(p) || p<-.00001 || p>1.00001) throw new IOException("Invalid sigmoid output");
                            min=Math.min(min,p);max=Math.max(max,p);sum+=p;
                        }
                        if(max-min<.0001f) throw new IOException("Collapsed mask: "+dir.getFileName());
                        int positive=0; BufferedImage alpha=new BufferedImage(320,320,BufferedImage.TYPE_BYTE_GRAY);
                        for(int i=0;i<mask.length;i++) { float p=(mask[i]-min)/(max-min); if(p>.5f) positive++;
                            alpha.getRaster().setSample(i%320,i/320,0,Math.round(p*255));
                        }
                        Path maskFile=dir.resolve("mask.png"); ImageIO.write(alpha,"png",maskFile.toFile());
                        composite(dir,alpha); alpha.flush();
                        rows.append(dir.getFileName()).append('\t').append(min).append('\t').append(max).append('\t')
                            .append(sum/mask.length).append('\t').append((double)positive/mask.length).append('\t').append(elapsed)
                            .append('\t').append(hash(maskFile)).append('\n');
                        count++;
                    }
                }
                if(count!=16) throw new IOException("Expected sixteen prepared cases");
                Files.writeString(ROOT.resolve("inference.tsv"),rows);
                report.append("cases=").append(count).append("\nfinite_outputs=true\nnoncollapsed_outputs=true\nsemantic_quality=NOT_MEASURED\noffline_android_first_use=NOT_TESTED\n");
            }
        }
        Files.writeString(ROOT.resolve("inference.properties"),report);
        // Small textual evidence only, not a corpus/model; retained for review outside ignored build outputs.
        Path evidence=Path.of("tools/segmentation/inference-evidence.txt");
        if(Files.exists(evidence)) throw new IOException("Evidence exists; preserve prior run rather than overwrite");
        Files.writeString(evidence,report);
        System.out.println(report);
    }
    private static void composite(Path dir,BufferedImage alpha) throws Exception {
        BufferedImage original=ImageIO.read(dir.resolve("image.png").toFile());
        BufferedImage resized=new BufferedImage(original.getWidth(),original.getHeight(),BufferedImage.TYPE_BYTE_GRAY);
        Graphics2D g=resized.createGraphics();
        try { g.setRenderingHint(RenderingHints.KEY_INTERPOLATION,RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            g.drawImage(alpha,0,0,resized.getWidth(),resized.getHeight(),null);
        } finally { g.dispose(); }
        BufferedImage out=new BufferedImage(original.getWidth(),original.getHeight(),BufferedImage.TYPE_INT_ARGB);
        for(int y=0;y<out.getHeight();y++) for(int x=0;x<out.getWidth();x++) {
            int pixel=original.getRGB(x,y), a=pixel>>>24;
            int value=resized.getRaster().getSample(x,y,0);
            int finalAlpha=a*value/255;
            if(finalAlpha>a) throw new IOException("Original alpha was increased");
            out.setRGB(x,y,finalAlpha<<24 | pixel&0xffffff);
        }
        ImageIO.write(out,"png",dir.resolve("composite.png").toFile());
        original.flush(); resized.flush();out.flush();
    }
    private static String hash(Path p) throws Exception { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(p))); }
}
