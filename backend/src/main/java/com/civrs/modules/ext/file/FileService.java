package com.civrs.modules.ext.file;

import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import com.civrs.common.exception.BizException;
import com.civrs.common.util.TimeUtil;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;


@Service
public class FileService {
    public record UploadedView(String fileId, String url, String mimeType, long size) {}
    public record LoadedFile(Path path, String mimeType) {}
    private static final long MAX_SIZE = 5L * 1024 * 1024;
    private final FileMapper mapper;
    private final Path storageDir;

    public FileService(FileMapper mapper, @Value("${app.file.storage-dir}") String storageDir) throws IOException {
        this.mapper = mapper; this.storageDir = Path.of(storageDir).toAbsolutePath().normalize();
        Files.createDirectories(this.storageDir);
    }

    public UploadedView upload(MultipartFile file, long operatorId) {
        if (file == null || file.isEmpty()) throw BizException.badRequest("VALIDATION_FAILED", "请选择要上传的图片");
        if (file.getSize() > MAX_SIZE) throw new BizException(413, "FILE_TOO_LARGE", "图片大小不能超过 5MB");
        byte[] bytes;
        try { bytes = file.getBytes(); } catch (IOException e) { throw new IllegalStateException("读取上传文件失败", e); }
        String kind = detectKind(bytes);
        if (kind == null) throw new BizException(400, "FILE_TYPE_INVALID", "仅支持 JPG、PNG、WebP 图片（不支持 SVG）");
        String ext = switch (kind) { case "image/jpeg" -> ".jpg"; case "image/png" -> ".png"; default -> ".webp"; };
        String stored = UUID.randomUUID().toString().replace("-", "") + ext;
        try { Files.write(storageDir.resolve(stored), bytes, StandardOpenOption.CREATE_NEW); }
        catch (IOException e) { throw new IllegalStateException("保存上传文件失败", e); }
        FileObject obj = new FileObject();
        obj.setOriginalName(file.getOriginalFilename() == null ? stored : file.getOriginalFilename());
        obj.setStoredName(stored); obj.setMimeType(kind); obj.setSizeBytes((long) bytes.length); obj.setUrl(""); obj.setCreatedBy(operatorId); obj.setCreatedAt(TimeUtil.now());
        mapper.insert(obj);
        String url = "/api/v1/files/" + obj.getId() + "/content";
        UpdateWrapper<FileObject> uw = new UpdateWrapper<>();
        uw.eq("id", obj.getId()).set("url", url);
        mapper.update(null, uw);
        return new UploadedView(String.valueOf(obj.getId()), url, kind, bytes.length);
    }

    public LoadedFile load(long id) {
        FileObject obj = mapper.selectById(id);
        if (obj == null) throw BizException.notFound("RESOURCE_NOT_FOUND", "文件不存在");
        Path p = storageDir.resolve(obj.getStoredName()).normalize();
        if (!p.startsWith(storageDir) || !Files.exists(p)) throw BizException.notFound("RESOURCE_NOT_FOUND", "文件不存在");
        return new LoadedFile(p, obj.getMimeType());
    }

    private String detectKind(byte[] b) {
        if (b.length >= 3 && (b[0] & 0xFF) == 0xFF && (b[1] & 0xFF) == 0xD8 && (b[2] & 0xFF) == 0xFF) return "image/jpeg";
        if (b.length >= 4 && (b[0] & 0xFF) == 0x89 && b[1] == 'P' && b[2] == 'N' && b[3] == 'G') return "image/png";
        if (b.length >= 12 && new String(b, 0, 4, StandardCharsets.US_ASCII).equals("RIFF") && new String(b, 8, 4, StandardCharsets.US_ASCII).equals("WEBP")) return "image/webp";
        return null;
    }
}

