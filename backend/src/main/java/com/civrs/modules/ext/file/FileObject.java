package com.civrs.modules.ext.file;

import com.baomidou.mybatisplus.annotation.IdType;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.LocalDateTime;
@TableName("file_object")
public class FileObject {
    @TableId(type = IdType.AUTO)
    private Long id;

    private String originalName;

    private String storedName;

    private String mimeType;

    private Long sizeBytes;

    private String url;

    private Long createdBy;

    private LocalDateTime createdAt;

    public FileObject() {}
    public FileObject(Long id, String originalName, String storedName, String mimeType, Long sizeBytes, String url, Long createdBy, LocalDateTime createdAt) {
        this.id = id;
        this.originalName = originalName;
        this.storedName = storedName;
        this.mimeType = mimeType;
        this.sizeBytes = sizeBytes;
        this.url = url;
        this.createdBy = createdBy;
        this.createdAt = createdAt;
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public String getOriginalName() { return originalName; }
    public void setOriginalName(String originalName) { this.originalName = originalName; }

    public String getStoredName() { return storedName; }
    public void setStoredName(String storedName) { this.storedName = storedName; }

    public String getMimeType() { return mimeType; }
    public void setMimeType(String mimeType) { this.mimeType = mimeType; }

    public Long getSizeBytes() { return sizeBytes; }
    public void setSizeBytes(Long sizeBytes) { this.sizeBytes = sizeBytes; }

    public String getUrl() { return url; }
    public void setUrl(String url) { this.url = url; }

    public Long getCreatedBy() { return createdBy; }
    public void setCreatedBy(Long createdBy) { this.createdBy = createdBy; }

    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }

}
