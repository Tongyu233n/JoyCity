package com.tongyu.joycity.framework;

import com.tongyu.joycity.common.*;
import com.tongyu.joycity.framework.Sessions.Principal;
import java.awt.image.BufferedImage;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import javax.imageio.*;
import javax.imageio.stream.MemoryCacheImageInputStream;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.*;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import static com.tongyu.joycity.common.ErrorCode.*;
import static com.tongyu.joycity.framework.CityDb.require;
import static com.tongyu.joycity.framework.Sessions.Scope.*;

@RestController
public class Images {
    private static final String URL = "/api/v1/media/";
    private final CityDb db;
    private final Path root;

    Images(CityDb db, @Value("${joycity.upload-dir}") String directory) {
        this.db=db;
        root=Path.of(directory).toAbsolutePath().normalize();
    }

    public record Image(long id, String url) {}

    private static String folder(Principal principal) {
        return switch (principal.scope()) {
            case USER -> "user";
            case MERCHANT -> "store";
            case PLATFORM -> "news";
            case APPLICANT -> "private";
            default -> throw new BusinessException(FORBIDDEN);
        };
    }

    // File identity, category and ownership come from the authenticated request.
    @Access({USER, PLATFORM, MERCHANT, APPLICANT})
    @PostMapping(value="/files", consumes=MediaType.MULTIPART_FORM_DATA_VALUE)
    ApiResult<Image> upload(@RequestAttribute Principal principal, @RequestPart MultipartFile file) throws IOException {
        String kind=folder(principal);
        require(!file.isEmpty() && file.getSize()<=5*1024*1024,INVALID,"图片大小应在 5 MB 以内");
        // Decode a bounded image, then re-encode pixels only. Original names and EXIF are discarded.
        BufferedImage image;
        String format;
        try (var input=new MemoryCacheImageInputStream(file.getInputStream())) {
            var readers=ImageIO.getImageReaders(input);
            require(readers.hasNext(),INVALID,"请选择 JPG 或 PNG 图片");
            var reader=readers.next();
            try {
                reader.setInput(input,true,true);
                format=reader.getFormatName().toLowerCase(Locale.ROOT);
                require(format.equals("png") || format.equals("jpeg"),INVALID,"请选择 JPG 或 PNG 图片");
                int w=reader.getWidth(0),h=reader.getHeight(0);
                require(w>0 && h>0 && w<=8192 && h<=8192 && (long)w*h<=16_000_000,
                        INVALID,"图片尺寸过大，请缩小后上传");
                image=reader.read(0);
            } finally {reader.dispose();}
        } catch (IOException | IllegalArgumentException ex) {
            throw new BusinessException(INVALID,"无法读取图片，请重新选择");
        }
        String filename=UUID.randomUUID()+"."+format;
        String path=kind+"/"+filename;
        Path dest=root.resolve(path);
        Files.createDirectories(dest.getParent());
        try {
            try(var out=Files.newOutputStream(dest,StandardOpenOption.CREATE_NEW)){
                require(ImageIO.write(image,format,out), INVALID, "无法保存该图片");
            }
            long size=Files.size(dest);
            require(size<=10*1024*1024, INVALID,"图片尺寸过大，请缩小后上传");
            long id=db.insert("INSERT INTO jc_file(owner_id,path,mime,bytes) VALUES(?,?,?,?)",
                    principal.userId(),path,"image/"+format,size);
            return ApiResult.success(new Image(id,kind.equals("private")?null:URL+path));
        } catch(IOException|RuntimeException e) {
            Files.deleteIfExists(dest);
            throw e;
        } finally {image.flush();}
    }

    public String owned(long id,long uid,String kind) {
        var path=db.text("SELECT path FROM jc_file WHERE id=? AND owner_id=?",id,uid);
        require(path!=null && path.startsWith(kind+"/"), INVALID, "请重新上传图片");
        return URL+path;
    }

    @Access({PLATFORM, MERCHANT, APPLICANT, USER})
    @GetMapping("/files/{id}")
    ResponseEntity<Resource> preview(@PathVariable long id,@RequestAttribute Principal principal){
        var path=db.text("SELECT path FROM jc_file WHERE id=? AND owner_id=? AND path LIKE ?",
                id,principal.userId(),folder(principal)+"/%");
        if(principal.scope()==PLATFORM && path==null) {
            path=db.text("""
                SELECT f.path FROM jc_file f WHERE id=? AND
                (f.path LIKE 'news/%' OR (f.path LIKE 'private/%' AND EXISTS(SELECT 1 FROM jc_merchant m WHERE m.license_file_id=f.id)))
                """,id);
        }
        require(path!=null,NOT_FOUND,"未找到图片");
        return serve(path);
    }

    @Access(PUBLIC)
    @GetMapping("/media/{kind}/{name}")
    ResponseEntity<Resource> read(@PathVariable String kind,@PathVariable String name){
        String path=kind+"/"+name;
        boolean published=switch(kind) {
            case "news" -> db.find("""
                SELECT f.id FROM jc_file f JOIN jc_news_card c ON c.cover_id=f.id JOIN jc_news n ON n.id=c.news_id
                WHERE f.path=? AND c.deleted=0 AND n.status='PUBLISHED' AND (n.expires_at IS NULL OR n.expires_at>NOW()) LIMIT 1
                """,path)!=null;
            case "store" -> db.find("SELECT id FROM jc_shop WHERE cover=? LIMIT 1",URL+path)!=null;
            case "user" -> db.find("SELECT id FROM jc_user WHERE avatar=? AND status='ACTIVE' LIMIT 1",URL+path)!=null ||
                 db.find("""
                 SELECT n.id FROM jc_note n JOIN jc_note_card c ON c.note_id=n.id
                 WHERE n.status='PUBLISHED' AND c.deleted=0 AND JSON_CONTAINS(n.images,JSON_QUOTE(?)) LIMIT 1
                 """,URL+path)!=null;
            default -> false;
        };
        require(published,NOT_FOUND,"未找到图片");
        return serve(path);
    }

    private ResponseEntity<Resource> serve(String path) {
        var file=root.resolve(path).normalize();
        require(path.matches("(user|store|news|private)/[a-f0-9-]{36}[.](jpeg|png)") &&
                file.startsWith(root) && Files.isRegularFile(file),NOT_FOUND,"未找到图片");
        return ResponseEntity.ok().header("X-Content-Type-Options","nosniff")
                .contentType(path.endsWith(".png")?MediaType.IMAGE_PNG:MediaType.IMAGE_JPEG)
                .body(new FileSystemResource(file));
    }
}
