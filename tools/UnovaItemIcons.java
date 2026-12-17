import java.io.IOException;
import java.nio.file.*;
import java.security.MessageDigest;
import java.util.*;
import java.util.zip.ZipFile;

/** Import the supplied 24 px bag icons unchanged. Run at project root with the original ZIP. */
class UnovaItemIcons {
    public static void main(String[] args)throws Exception{
        if(args.length<1||args.length>2)throw new IllegalArgumentException(
                "java tools/UnovaItemIcons.java 图标包.zip [输出目录]");
        Path out=Path.of(args.length==2?args[1]:"src/main/resources/art/held");
        var icons=new TreeMap<Integer,byte[]>();
        var digest=MessageDigest.getInstance("SHA-256");
        try(var zip=new ZipFile(args[0])){
            for(String row:Files.readAllLines(Path.of("tools/data/unova/item-icons.tsv"))){
                if(row.startsWith("#")||row.isBlank())continue;
                String[] fields=row.split("\t");
                int id=Integer.parseInt(fields[0]);
                if(!(id>=116&&id<=119||id>=538&&id<=564)||icons.containsKey(id))
                    throw new IOException("意外或重复的图标编号 "+id);
                var entry=zip.getEntry("宝可梦_道具图标_31件/"+fields[1]);
                if(entry==null||entry.getSize()>65536)throw new IOException("缺失或过大的图标 "+id);
                try(var in=zip.getInputStream(entry)){
                    byte[] bytes=in.readNBytes(65537);
                    if(!HexFormat.of().formatHex(digest.digest(bytes)).equals(fields[2]))
                        throw new IOException("原图校验失败 "+id);
                    icons.put(id,bytes);
                }
            }
        }
        if(icons.size()!=31)throw new IOException("图标清单不完整");
        Files.createDirectories(out);
        for(var icon:icons.entrySet())Files.write(out.resolve(icon.getKey()+".png"),icon.getValue());
        System.out.println("已核验并导入 31 枚合众背包图标");
    }
}
