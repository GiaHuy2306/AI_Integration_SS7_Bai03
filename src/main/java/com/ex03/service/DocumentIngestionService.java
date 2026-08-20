package com.ex03.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.document.Document;
import org.springframework.ai.reader.markdown.MarkdownDocumentReader;
import org.springframework.ai.reader.markdown.config.MarkdownDocumentReaderConfig;
import org.springframework.ai.transformer.splitter.TokenTextSplitter;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class DocumentIngestionService {

    private static final Logger log = LoggerFactory.getLogger(DocumentIngestionService.class);

    // Cấu hình tối ưu cho tài liệu hướng dẫn quy trình nghiệp vụ CRM (10,000 từ)
    private static final int CHUNK_SIZE = 800;             // Đủ chứa trọn vẹn 1 quy trình/điều khoản nghiệp vụ
    private static final int MIN_CHUNK_SIZE_CHARS = 350;    // Tránh tạo các chunk rác quá ngắn
    private static final int MIN_CHUNK_LENGTH_TO_EMBED = 5; // Độ dài tối thiểu hợp lệ để tạo vector
    private static final int MAX_NUM_CHUNKS = 10000;        // Giới hạn an toàn số lượng chunk cho tài liệu lớn
    private static final boolean KEEP_SEPARATOR = true;     // Giữ nguyên ký tự ngắt để bảo toàn cấu trúc cú pháp

    private final VectorStore vectorStore;

    @Autowired
    public DocumentIngestionService(VectorStore vectorStore) {
        this.vectorStore = vectorStore;
    }

    /**
     * Nạp và phân mảnh tài liệu Markdown quy trình bảo hành vào Vector Store
     * đảm bảo không mất mát ngữ nghĩa và tối ưu hóa cho truy vấn tương đồng Cosine.
     *
     * @param resource File tài liệu Markdown (CRM Guideline)
     */
    public void ingest(Resource resource) {
        log.info("Bắt đầu quá trình nạp tài liệu: {}", resource.getFilename());

        // 1. Cấu hình Markdown Reader để bảo tồn metadata và tiêu đề phân cấp
        MarkdownDocumentReaderConfig readerConfig = MarkdownDocumentReaderConfig.builder()
                .withHorizontalRuleCreateDocument(false) // Không ngắt document theo đường kẻ ngang để tránh mất ngữ cảnh
                .withIncludeCodeBlock(true)              // Giữ lại các bảng thông số kỹ thuật và code block
                .withIncludeBlockquote(true)             // Giữ lại các ghi chú quan trọng trong blockquote
                .build();

        MarkdownDocumentReader reader = new MarkdownDocumentReader(resource, readerConfig);
        List<Document> rawDocs = reader.read();
        log.info("Đã đọc {} documents thô từ tài liệu nguồn.", rawDocs.size());

        // 2. Cấu hình TokenTextSplitter tối ưu giải quyết triệt để lỗi mất mát ngữ nghĩa
        TokenTextSplitter splitter = new TokenTextSplitter(
                CHUNK_SIZE,
                MIN_CHUNK_SIZE_CHARS,
                MIN_CHUNK_LENGTH_TO_EMBED,
                MAX_NUM_CHUNKS,
                KEEP_SEPARATOR
        );

        // 3. Thực hiện phân mảnh tài liệu với độ phủ ngữ nghĩa tối ưu
        List<Document> splitDocs = splitter.apply(rawDocs);
        log.info("Đã phân mảnh tài liệu thành {} chunks chuẩn ngữ nghĩa.", splitDocs.size());

        // 4. Lưu trữ các chunk và vector embedding tương ứng vào PostgreSQL (pgvector)
        vectorStore.accept(splitDocs);
        log.info("Hoàn tất nạp dữ liệu vào Vector Store thành công.");
    }
}
