package com.civrs.modules.ext.file;

import com.civrs.common.api.ApiResponse;
import com.civrs.security.SecurityUtils;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;


@RestController
@RequestMapping("/api/v1/files")
public class FileController {
    private final FileService service;
    public FileController(FileService service) { this.service = service; }
    @PostMapping("/images")
    @PreAuthorize("hasAnyRole('VENUE_ADMIN','SYSTEM_ADMIN')")
    public ApiResponse<FileService.UploadedView> upload(@RequestParam("file") MultipartFile file) {
        return ApiResponse.ok(service.upload(file, SecurityUtils.userId()));
    }
    @io.swagger.v3.oas.annotations.security.SecurityRequirements
    @GetMapping("/{id}/content")
    public ResponseEntity<Resource> content(@PathVariable long id) {
        FileService.LoadedFile f = service.load(id);
        MediaType type;
        try { type = MediaType.parseMediaType(f.mimeType()); } catch (Exception e) { type = MediaType.APPLICATION_OCTET_STREAM; }
        return ResponseEntity.ok().contentType(type).header(HttpHeaders.CACHE_CONTROL, "public, max-age=86400")
                .body(new FileSystemResource(f.path()));
    }
}
