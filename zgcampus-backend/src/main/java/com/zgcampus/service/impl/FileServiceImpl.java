package com.zgcampus.service.impl;

import com.zgcampus.common.BusinessException;
import com.zgcampus.common.ResultCode;
import com.zgcampus.service.FileService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * 文件服务实现类
 * 图片保存到本地磁盘，按日期分目录存放
 */
@Slf4j
@Service
public class FileServiceImpl implements FileService {

    /** 允许的图片扩展名白名单（只认后缀，不认用户传的文件名本身） */
    private static final Set<String> ALLOWED_EXTENSIONS = Set.of("jpg", "jpeg", "png", "gif", "webp");

    /** 单张图片大小上限：5MB（与 application.yml 中 multipart 限制保持一致） */
    private static final long MAX_SIZE = 5 * 1024 * 1024;

    /**
     * 各格式的文件头签名（magic number），用来校验"内容真的是图片"
     * 扩展名和 Content-Type 都是客户端说了算、可以随便伪造的，
     * 只有文件头是文件本身的内容，改不掉（除非真的是图片）
     */
    private static final Map<String, byte[]> MAGIC_NUMBERS = Map.of(
            "jpg", new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF},
            "jpeg", new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF},
            "png", new byte[]{(byte) 0x89, 'P', 'N', 'G'},
            "gif", new byte[]{'G', 'I', 'F', '8'},
            "webp", new byte[]{'R', 'I', 'F', 'F'}
    );

    /** 日期目录格式：2026/10/20 */
    private static final DateTimeFormatter DATE_FORMATTER = DateTimeFormatter.ofPattern("yyyy/MM/dd");

    @Value("${file.upload-dir}")
    private String uploadDir;

    @Value("${file.access-prefix}")
    private String accessPrefix;

    @Override
    public String uploadImage(MultipartFile file) {
        // 1. 基础校验：不能为空、不能超过大小上限
        if (file == null || file.isEmpty()) {
            throw new BusinessException(ResultCode.BAD_REQUEST.getCode(), "上传的图片不能为空");
        }
        if (file.getSize() > MAX_SIZE) {
            throw new BusinessException(ResultCode.BAD_REQUEST.getCode(), "图片大小不能超过 5MB");
        }

        // 2. 校验扩展名：只允许白名单里的图片格式
        String extension = getExtension(file.getOriginalFilename());
        if (!ALLOWED_EXTENSIONS.contains(extension)) {
            throw new BusinessException(ResultCode.BAD_REQUEST.getCode(),
                    "只支持 jpg / jpeg / png / gif / webp 格式的图片");
        }

        // 3. 校验 Content-Type：防止把非图片文件改成 .jpg 后缀混进来
        String contentType = file.getContentType();
        if (contentType == null || !contentType.startsWith("image/")) {
            throw new BusinessException(ResultCode.BAD_REQUEST.getCode(), "只能上传图片文件");
        }

        // 4. 校验文件头签名：上面两项都是客户端给的，可以被伪造，
        //    这一项读文件本身的内容，改后缀的文件过不了这关
        checkMagicNumber(file, extension);

        // 5. 生成文件名：UUID + 白名单后缀。
        //    不直接用用户传的文件名，可以同时避免三件事：
        //    重名覆盖、中文/特殊字符乱码、../../ 之类的路径遍历攻击
        String datePath = LocalDate.now().format(DATE_FORMATTER);
        String fileName = UUID.randomUUID().toString().replace("-", "") + "." + extension;
        String relativePath = datePath + "/" + fileName;

        // 6. 写磁盘（目录不存在则自动创建）
        try {
            Path targetDir = Paths.get(uploadDir).toAbsolutePath().normalize().resolve(datePath);
            Files.createDirectories(targetDir);
            file.transferTo(targetDir.resolve(fileName).toFile());
        } catch (IOException e) {
            log.error("图片保存失败：{}", relativePath, e);
            throw new BusinessException(ResultCode.ERROR.getCode(), "图片保存失败，请稍后重试");
        }

        // 7. 返回可访问的 URL，前端保存到帖子/用户资料里
        String url = accessPrefix + "/" + relativePath;
        log.info("图片上传成功：{}", url);
        return url;
    }

    /**
     * 校验文件头签名（magic number）
     * 比如 PNG 文件的前 4 个字节固定是 89 50 4E 47
     */
    private void checkMagicNumber(MultipartFile file, String extension) {
        byte[] expected = MAGIC_NUMBERS.get(extension);
        byte[] header = new byte[expected.length];
        try (InputStream in = file.getInputStream()) {
            if (in.read(header) < expected.length) {
                throw new BusinessException(ResultCode.BAD_REQUEST.getCode(), "文件内容不是合法的图片");
            }
        } catch (IOException e) {
            log.error("读取上传文件失败", e);
            throw new BusinessException(ResultCode.ERROR.getCode(), "读取上传文件失败");
        }
        for (int i = 0; i < expected.length; i++) {
            if (header[i] != expected[i]) {
                throw new BusinessException(ResultCode.BAD_REQUEST.getCode(),
                        "文件内容不是合法的图片（后缀与实际内容不符）");
            }
        }
    }

    /**
     * 取文件扩展名（小写）。
     * 只从原始文件名里截取后缀用于白名单校验，不参与最终文件名的拼接
     */
    private String getExtension(String filename) {
        if (!StringUtils.hasText(filename) || !filename.contains(".")) {
            return "";
        }
        return filename.substring(filename.lastIndexOf('.') + 1).toLowerCase();
    }
}