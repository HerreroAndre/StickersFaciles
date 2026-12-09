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

/**
 * Reproducible evaluation inputs only. No Android dependency and no application model adoption.
 * Run from repository root using a JDK: java tools/segmentation/PrepareEvaluation.java
 * All generated downloads/images/tensors stay under app/build/phase4b-evaluation.
 */
public class PrepareEvaluation {
    private static final Path ROOT = Path.of("app/build/phase4b-evaluation");
    private static final String MODEL_SHA = "558136589a47e97f53944ac3f65ba56f4efb5f6bae8e92b573e7c463d20fdb58";
    private static final HttpClient CLIENT = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NORMAL)
        .connectTimeout(Duration.ofSeconds(20)).build();
    private record Source(String name, String url, String sha, String license, String author) {}
    private static final String DATA = "https://raw.githubusercontent.com/scikit-image/scikit-image/v0.25.2/skimage/data/";
    private static final Source[] SOURCES = {
        new Source("astronaut", DATA + "astronaut.png", "88431cd9653ccd539741b555fb0a46b61558b301d4110412b5bc28b5e3ea6cb5",
            "Public domain", "NASA / Eileen Collins portrait"),
        new Source("chelsea", DATA + "chelsea.png", "596aa1e7cb875eb79f437e310381d26b338a81c2da23439704a73c4651e8c4bb",
            "CC0", "Stefan van der Walt"),
        new Source("coffee", DATA + "coffee.png", "cc02f8ca188b167c775a7101b5d767d1e71792cf762c33d6fa15a4599b5a8de7",
            "CC0", "Rachel Michetti"),
        new Source("camera", DATA + "camera.png",
            "b0793d2adda0fa6ae899c03989482bff9a42d3d5690fc7e3648f2795d730c23a", "CC0", "Lav Varshney")
    };
    public static void main(String[] args) throws Exception {
        if (!Files.isRegularFile(Path.of("app/build.gradle.kts"))) throw new IOException("Run from repository root");
        Files.createDirectories(ROOT);
        Path model = ROOT.resolve("candidate/u2netp.tflite");
        download("https://huggingface.co/wasi-master/u2netp-tflite/resolve/main/u2netp.tflite", model, MODEL_SHA, 8_000_000);
        byte[] header;
        try (InputStream in = Files.newInputStream(model)) { header = in.readNBytes(8); }
        if (Files.size(model) != 4_575_464L || header.length != 8 ||
            !Arrays.equals(Arrays.copyOfRange(header, 4, 8), new byte[]{84,70,76,51})) throw new IOException("Not the expected TFLite flatbuffer");
        System.out.println("CANDIDATE bytes=" + Files.size(model) + " sha256=" + hash(model) + " format=TFL3; NOT adopted");
        StringBuilder manifest = new StringBuilder("case\tsource\tlicense\tauthor\ttransformation\tsha256\tinput_sha256\n");
        int count = 0;
        for (Source s : SOURCES) {
            Path source = ROOT.resolve("sources/" + s.name + ".png");
            download(s.url, source, s.sha, 24_000_000);
            BufferedImage original = ImageIO.read(source.toFile());
            if (original == null) throw new IOException("Unsupported corpus image");
            // Four originals and twelve explicit derivatives: 16 cases, four independent photographs.
            String fourth = s.name.equals("astronaut") || s.name.equals("coffee") ? "meme" : "illustration";
            for (String mode : new String[]{"original", "low-contrast", "prior-alpha", fourth}) {
                BufferedImage image = variant(original, mode);
                String id = s.name + "-" + mode;
                Path caseDir = ROOT.resolve("corpus/" + id); Files.createDirectories(caseDir.resolve("input"));
                Path png = caseDir.resolve("image.png"); ImageIO.write(image, "png", png.toFile());
                Path input = caseDir.resolve("input/input.1.raw");
                Files.write(input, preprocess(image));
                manifest.append(id).append('\t').append(s.url).append('\t').append(s.license).append('\t')
                    .append(s.author).append('\t').append(mode).append('\t').append(hash(png)).append('\t').append(hash(input)).append('\n');
                image.flush(); count++;
            }
            original.flush();
        }
        Files.writeString(ROOT.resolve("corpus.tsv"), manifest);
        System.out.println("PREPARED cases=" + count + " independent_photographs=4; inference and semantic quality NOT verified");
    }
    private static BufferedImage variant(BufferedImage original, String mode) {
        double scale = Math.min(1, 900.0 / Math.max(original.getWidth(), original.getHeight()));
        int w = Math.max(1, (int)(original.getWidth() * scale)), h = Math.max(1, (int)(original.getHeight() * scale));
        BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = out.createGraphics();
        try { g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            g.drawImage(original, 0, 0, w, h, null);
        } finally { g.dispose(); }
        if (mode.equals("low-contrast") || mode.equals("prior-alpha") || mode.equals("illustration")) {
            for (int y=0; y<h; y++) for (int x=0; x<w; x++) {
                int p = out.getRGB(x,y), a = p >>> 24, r = p >> 16 & 255, b = p & 255, green = p >> 8 & 255;
                if (mode.equals("low-contrast")) { r = 112+r/5; green = 112+green/5; b = 112+b/5; }
                if (mode.equals("illustration")) { r = (r/64)*64; green = (green/64)*64; b = (b/64)*64; }
                if (mode.equals("prior-alpha")) a = a * x / Math.max(1,w-1);
                out.setRGB(x,y,a<<24 | r<<16 | green<<8 | b);
            }
        }
        if (mode.equals("meme")) {
            g = out.createGraphics();
            try {
                g.setFont(new Font("SansSerif", Font.BOLD, Math.max(16,w/15)));
                g.setColor(Color.BLACK); g.drawString("UN DÍA DIFERENTE", 10, Math.max(20,h/9)+2);
                g.setColor(Color.WHITE); g.drawString("UN DÍA DIFERENTE", 8, Math.max(18,h/9));
            } finally { g.dispose(); }
        }
        return out;
    }
    private static byte[] preprocess(BufferedImage original) {
        // rembg/U2NETP contract: RGB resized to 320 square, per-image max, then ImageNet mean/std.
        BufferedImage image = new BufferedImage(320,320,BufferedImage.TYPE_INT_RGB);
        Graphics2D g = image.createGraphics();
        try { g.setColor(Color.WHITE); g.fillRect(0,0,320,320);
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            g.drawImage(original,0,0,320,320,null);
        } finally { g.dispose(); }
        int[] pixels = image.getRGB(0,0,320,320,null,0,320); int max = 0;
        for (int p : pixels) max = Math.max(max, Math.max(p>>16&255,Math.max(p>>8&255,p&255)));
        float[] mean = {.485f,.456f,.406f}, std = {.229f,.224f,.225f};
        ByteBuffer out = ByteBuffer.allocate(320*320*3*4).order(ByteOrder.LITTLE_ENDIAN);
        for (int p : pixels) for (int channel=0;channel<3;channel++) {
            int value = p >> (16-channel*8) & 255;
            out.putFloat(((max==0?0f:(float)value/max)-mean[channel])/std[channel]);
        }
        image.flush(); return out.array();
    }
    private static void download(String url, Path file, String sha, long limit) throws Exception {
        if (Files.isRegularFile(file) && hash(file).equals(sha)) return;
        Files.createDirectories(file.getParent()); Path temp = file.resolveSibling(file.getFileName()+".part");
        HttpRequest request = HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(90))
            .header("User-Agent","StickersFaciles-Phase4B-evaluation").GET().build();
        HttpResponse<InputStream> response = CLIENT.send(request,HttpResponse.BodyHandlers.ofInputStream());
        try (InputStream in = response.body(); OutputStream output = Files.newOutputStream(temp)) {
            if (response.statusCode()!=200) throw new IOException("Download HTTP " + response.statusCode() + " for " + URI.create(url).getHost());
            byte[] buf = new byte[65536]; long total=0; int n;
            while ((n=in.read(buf))!=-1) { total+=n; if(total>limit) throw new IOException("Download exceeds limit"); output.write(buf,0,n); }
        }
        if (!hash(temp).equals(sha)) throw new IOException("SHA-256 mismatch; refusing artifact");
        Files.move(temp,file,StandardCopyOption.REPLACE_EXISTING);
    }
    private static String hash(Path file) throws Exception {
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        try(InputStream in=Files.newInputStream(file)) { byte[] b=new byte[65536]; int n; while((n=in.read(b))!=-1) digest.update(b,0,n); }
        return HexFormat.of().formatHex(digest.digest());
    }
}
