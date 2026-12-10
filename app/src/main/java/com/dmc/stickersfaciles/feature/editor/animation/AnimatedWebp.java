package com.dmc.stickersfaciles.feature.editor.animation;

import java.io.*;
import java.util.*;

/** Bounded RIFF container layer. Pixels are encoded/decoded by the platform, never fabricated here.
 * Implements the public WebP container spec; independent host verification uses libwebp webpmux/dwebp. */
public final class AnimatedWebp {
    public static final int MAX_FRAMES = 200000;
    public static final long MAX_BYTES = 268435456L;
    public static final class Frame {
        public final int x,y,width,height,durationMs,flags;
        public final long payloadOffset,payloadBytes;
        Frame(int x,int y,int w,int h,int ms,int flags,long offset,long bytes) {
            this.x=x;this.y=y;width=w;height=h;durationMs=ms;this.flags=flags;payloadOffset=offset;payloadBytes=bytes;
        }
    }
    public static final class Info {
        public final int width,height,loopCount,background;
        public final boolean alpha;
        public final boolean advancedMetadata;
        public final List<Frame> frames;
        Info(int w,int h,int loops,int bg,boolean alpha,List<Frame> frames) {
            this(w,h,loops,bg,alpha,frames,false);
        }
        Info(int w,int h,int loops,int bg,boolean alpha,List<Frame> frames,boolean metadata) {
            width=w;height=h;loopCount=loops;background=bg;this.alpha=alpha;this.frames=Collections.unmodifiableList(frames);advancedMetadata=metadata;
        }
        public long durationMs() { long sum=0;for(Frame f:frames)sum+=f.durationMs;return sum; }
    }
    public static final class SizeLimitException extends IOException { public SizeLimitException() { super("WebP budget exceeded"); } }
    static void check(boolean value) throws IOException { if(!value)throw new IOException("Invalid WebP container"); }
    static int u24(RandomAccessFile f)throws IOException { return f.readUnsignedByte() | f.readUnsignedByte()<<8 | f.readUnsignedByte()<<16; }
    static long u32(RandomAccessFile f)throws IOException { return Integer.reverseBytes(f.readInt()) & 0xffffffffL; }
    static String tag(RandomAccessFile f)throws IOException { byte[] b=new byte[4];f.readFully(b);return new String(b,"US-ASCII"); }
    static void le(RandomAccessFile f,long value,int count)throws IOException { for(int i=0;i<count;i++)f.write((int)(value>>(8*i))&255); }
    static long next(RandomAccessFile f,long size,long end)throws IOException {
        long n=f.getFilePointer()+size+(size&1);check(size>=0 && n<=end);return n;
    }
    public static Info inspect(File file)throws IOException {
        check(file.length()>=12 && file.length()<=MAX_BYTES);
        try(RandomAccessFile f=new RandomAccessFile(file,"r")){
            check(tag(f).equals("RIFF"));long end=u32(f)+8;check(end==f.length() && tag(f).equals("WEBP"));
            int w=0,h=0,loops=-1,bg=0;boolean alpha=false,extended=false,animation=false,still=false,metadata=false;
            List<Frame> frames=new ArrayList<>();
            while(f.getFilePointer()<end){
                check(end-f.getFilePointer()>=8);
                String type=tag(f);long size=u32(f),stop=next(f,size,end);
                switch(type){
                    case "VP8X":
                        check(!extended && f.getFilePointer()==20 && size==10);
                        extended=true;int flags=f.readUnsignedByte();check((flags&0xc1)==0);
                        alpha=(flags&16)!=0;animation=(flags&2)!=0;
                        check(u24(f)==0);w=u24(f)+1;h=u24(f)+1;check((long)w*h<=0xffffffffL);break;
                    case "ANIM":
                        check(extended && animation && loops<0 && frames.isEmpty() && size==6);
                        bg=(int)u32(f);loops=f.readUnsignedByte()|f.readUnsignedByte()<<8;break;
                    case "ANMF":
                        check(animation && loops>=0 && size>=24 && frames.size()<MAX_FRAMES && !still);
                        int x=u24(f)*2,y=u24(f)*2,fw=u24(f)+1,fh=u24(f)+1,ms=u24(f),fl=f.readUnsignedByte();
                        check((fl&~3)==0 && (long)x+fw<=w && (long)y+fh<=h);
                        long offset=f.getFilePointer();validatePayload(f,size-16,fw,fh);
                        frames.add(new Frame(x,y,fw,fh,ms,fl,offset,size-16));break;
                    case "VP8 ": case "VP8L":
                        check(!animation && !still);still=true;
                        int[] dims=dimensions(f,type,size);
                        if(!extended){w=dims[0];h=dims[1];alpha=type.equals("VP8L") && dims[2]!=0;}
                        else check(w==dims[0] && h==dims[1]);break;
                    case "ICCP": case "EXIF": metadata=true;break;
                    case "ALPH": check(!animation && extended && !still && size>0);break;
                    default: break; // Unknown metadata is bounded and skipped according to RIFF.
                }
                f.seek(stop);
            }
            check(w>0 && h>0 && (animation ? loops>=0 && !frames.isEmpty() : still));
            return new Info(w,h,Math.max(0,loops),bg,alpha,frames,metadata);
        }
    }
    private static int[] dimensions(RandomAccessFile f,String type,long size)throws IOException {
        if(type.equals("VP8L")){
            check(size>=5 && f.readUnsignedByte()==0x2f);long bits=u32(f);check((bits>>>29)==0);
            return new int[]{(int)(bits&16383)+1,(int)((bits>>>14)&16383)+1,(int)((bits>>>28)&1)};
        }
        check(size>=10);int a=f.readUnsignedByte(),b=f.readUnsignedByte(),c=f.readUnsignedByte();
        check((a&1)==0 && (a&16)!=0 && f.readUnsignedByte()==0x9d && f.readUnsignedByte()==1 && f.readUnsignedByte()==0x2a);
        int w=(f.readUnsignedByte()|f.readUnsignedByte()<<8)&16383,h=(f.readUnsignedByte()|f.readUnsignedByte()<<8)&16383;
        check(w>0 && h>0);return new int[]{w,h,0};
    }
    private static void validatePayload(RandomAccessFile f,long size,int w,int h)throws IOException {
        long end=f.getFilePointer()+size;boolean image=false,alpha=false;
        while(f.getFilePointer()<end){
            check(end-f.getFilePointer()>=8);String type=tag(f);long n=u32(f),stop=next(f,n,end);
            if(type.equals("ALPH")){check(!alpha && !image && n>0);alpha=true;}
            else {
                check((type.equals("VP8 ") || type.equals("VP8L")) && !image);
                check(!type.equals("VP8L") || !alpha);
                int[] dims=dimensions(f,type,n);check(dims[0]==w && dims[1]==h);image=true;
            }
            f.seek(stop);
        }
        check(image && f.getFilePointer()==end);
    }
    /** Extract one bounded ANMF payload as a standalone still WebP for ImageDecoder. */
    public static byte[] standalone(File file,Frame frame)throws IOException {
        check(frame.payloadBytes<=33554432 && frame.payloadBytes>0);
        ByteArrayOutputStream out=new ByteArrayOutputStream((int)frame.payloadBytes+30);
        DataOutputStream d=new DataOutputStream(out);
        d.writeBytes("RIFF");writeLE(d,frame.payloadBytes+22,4);d.writeBytes("WEBP");
        d.writeBytes("VP8X");writeLE(d,10,4);d.writeByte(16);writeLE(d,0,3);
        writeLE(d,frame.width-1,3);writeLE(d,frame.height-1,3);
        try(RandomAccessFile f=new RandomAccessFile(file,"r")){
            check(frame.payloadOffset+frame.payloadBytes<=f.length());f.seek(frame.payloadOffset);
            byte[] buffer=new byte[8192];long left=frame.payloadBytes;
            while(left>0){int n=(int)Math.min(left,buffer.length);f.readFully(buffer,0,n);d.write(buffer,0,n);left-=n;}
        }return out.toByteArray();
    }
    private static void writeLE(DataOutputStream out,long n,int count)throws IOException {for(int i=0;i<count;i++)out.writeByte((int)(n>>(i*8))&255);}
    /** Streaming full-canvas frames: replace/no disposal; each frame is independently compressed. */
    public static final class Writer implements Closeable {
        private final RandomAccessFile out;
        private final int width,height;
        private final long limit;
        private int count=0;
        private boolean finished=false;
        private boolean hasAlpha=false;
        public Writer(File file,int width,int height,int loops,long limit)throws IOException {
            check(width>0 && height>0 && width<=16383 && height<=16383 && loops>=0 && loops<=65535 && limit<=MAX_BYTES);
            this.width=width;this.height=height;this.limit=limit;
            out=new RandomAccessFile(file,"rw");
            try{
                out.setLength(0);out.writeBytes("RIFF");le(out,0,4);out.writeBytes("WEBP");
                out.writeBytes("VP8X");le(out,10,4);out.write(18);le(out,0,3);le(out,width-1,3);le(out,height-1,3);
                out.writeBytes("ANIM");le(out,6,4);le(out,0,4);le(out,loops,2);
            }catch(IOException e){out.close();throw e;}
        }
        public void add(byte[] still,int durationMs)throws IOException {
            check(!finished && durationMs>0 && durationMs<=0xffffff && count<MAX_FRAMES && still.length<=33554432);
            // Strip the still container/metadata; copy only ALPH + VP8 or VP8L.
            ByteArrayInputStream bin=new ByteArrayInputStream(still);DataInputStream in=new DataInputStream(bin);
            check(still.length>=12 && in.readInt()==0x52494646);
            check((Integer.reverseBytes(in.readInt())&0xffffffffL)+8==still.length && in.readInt()==0x57454250);
            ByteArrayOutputStream payload=new ByteArrayOutputStream();
            boolean image=false,alpha=false;
            while(in.available()>0){
                check(in.available()>=8);int tag=in.readInt();long n=Integer.reverseBytes(in.readInt())&0xffffffffL;
                check(n+(n&1)<=in.available());
                if(tag==0x414c5048 || tag==0x56503820 || tag==0x5650384c){
                    if(tag==0x414c5048){check(!alpha && !image);alpha=true;}
                    else {check(!image && !(tag==0x5650384c && alpha));image=true;}
                    DataOutputStream pd=new DataOutputStream(payload);pd.writeInt(tag);writeLE(pd,n,4);
                    byte[] part=new byte[(int)(n+(n&1))];in.readFully(part);pd.write(part);
                    hasAlpha |= tag==0x414c5048 || (tag==0x5650384c && n>=5 && (part[4]&16)!=0);
                } else {check(tag!=0x414e494d && tag!=0x414e4d46);int skipped=in.skipBytes((int)(n+(n&1)));check(skipped==n+(n&1));}
            }
            check(image);byte[] bytes=payload.toByteArray();
            if (out.length()+24L+bytes.length>limit) throw new SizeLimitException();
            out.writeBytes("ANMF");le(out,16L+bytes.length,4);
            le(out,0,3);le(out,0,3);le(out,width-1,3);le(out,height-1,3);le(out,durationMs,3);out.write(2);
            out.write(bytes);count++;
        }
        public void finish()throws IOException {
            check(!finished && count>=2);out.seek(20);out.write(2|(hasAlpha?16:0));out.seek(4);le(out,out.length()-8,4);out.getFD().sync();finished=true;
        }
        public void close()throws IOException {out.close();}
    }
}
