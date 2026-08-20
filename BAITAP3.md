# BÀI 3: Đọc hiểu & Dò lỗi - Khắc phục lỗi chia nhỏ văn bản sai cách (Bad Chunking Strategy)

## Khung làm bài của sinh viên

### 1. Phân tích lỗi sai & Hiện tượng:

Trong đoạn mã nguồn ban đầu:
```java
TokenTextSplitter splitter = new TokenTextSplitter(100, 0, 1, 1000, true);
```
Lập trình viên đã mắc phải 2 lỗi sai chí mạng trong chiến lược phân mảnh văn bản (Chunking Strategy):

#### a. Kích thước Chunk quá nhỏ (`chunkSize = 100` tokens):
* **Bản chất kỹ thuật:** 100 tokens tiếng Việt chỉ tương đương khoảng 50 - 70 từ.
* **Hậu quả - Phân mảnh ngữ cảnh (Context Fragmentation):** 
  * Một điều khoản quy trình bảo hành trong tài liệu CRM thường có cấu trúc logic phức tạp: `[Loại sự cố]` (sọc màn hình, lỗi nguồn) + `[Điều kiện áp dụng]` (thời hạn 7 ngày, có hóa đơn, máy không cấn móp) + `[Biện pháp xử lý]` (đổi mới nguyên hộp 100% hay chuyển TTBH sửa chữa linh kiện) + `[Ngoại lệ]` (lỗi do người dùng tác động).
  * Với 100 tokens, một quy trình hoàn chỉnh bị băm nát thành 3 - 4 đoạn nhỏ vụn. Các vector embedding được tạo ra từ các đoạn cụt này không thể nắm bắt được bức tranh toàn cảnh (Global Context), làm suy giảm nghiêm trọng chất lượng biểu diễn ngữ nghĩa trong không gian vector.

#### b. Hoàn toàn không có độ gối đầu (`chunkOverlap = 0` / tham số minChunkSize/overlap = 0):
* **Hậu quả - Hiện tượng đứt gãy ngữ nghĩa tại ranh giới cắt (Boundary Cut Semantic Loss):**
  * Khi `chunkOverlap = 0`, các câu văn nằm ngay tại ranh giới giữa 2 chunk sẽ bị cắt đôi một cách cơ học:
    * **Chunk 1:** `"...Nếu thiết bị phát sinh lỗi sọc màn hình do nhà sản xuất trong vòng 7 ngày đầu kể từ ngày mua hàng..."` *(Chỉ có điều kiện và lỗi, hoàn toàn không có hướng xử lý)*.
    * **Chunk 2:** `"...khách hàng sẽ được áp dụng chính sách 1 đổi 1 ngay lập tức bằng một thiết bị mới nguyên hộp..."` *(Chỉ có hướng xử lý, nhưng mất hẳn chủ ngữ, mốc thời gian 7 ngày và loại lỗi áp dụng)*.
  * **Tại sao Vector Search bị thất bại:** Khi người dùng hỏi *"Nếu thiết bị bị sọc màn hình sau 7 ngày mua thì được đổi mới hay sửa chữa?"*:
    * Câu hỏi chứa đồng thời [lỗi sọc màn hình], [mốc thời gian 7 ngày] và [đổi mới hay sửa chữa].
    * Cả Chunk 1 và Chunk 2 khi so khớp Cosine Similarity đều có điểm số tương đồng rất thấp (vì mỗi chunk chỉ chứa một nửa ý nghĩa câu hỏi). Cả hai chunk đều bị loại khỏi Top-K, hoặc nếu có được lấy vào Prompt thì LLM cũng không thể xâu chuỗi thông tin bị đứt gãy $\rightarrow$ LLM kết luận *"Tài liệu không đề cập đến thông tin này"* hoặc sinh ảo tưởng (Hallucination).

---

### 2. Giải pháp cấu hình Chunking tối ưu:

Để giải quyết triệt để lỗi mất mát ngữ nghĩa cho tài liệu nghiệp vụ CRM (Guideline 10,000 từ), chiến lược tối ưu cần áp dụng:

1. **Điều chỉnh `chunkSize` lên 500 – 800 tokens:**
   * Kích thước này đủ rộng để chứa trọn vẹn một điều khoản quy trình nghiệp vụ (gồm cả điều kiện, quy trình xử lý, thời gian cam kết và ngoại lệ).
   * Phù hợp tối ưu với Context Window của các Embedding Model phổ biến (OpenAI `text-embedding-3-small`: 8191 tokens; Ollama models: 2048 - 8192 tokens) và không làm loãng thông tin.

2. **Cấu hình `chunkOverlap` đạt 100 – 150 tokens (~15% – 20% của Chunk Size):**
   * Đảm bảo tính liên tục của mạch văn (Semantic Continuity). Các câu nằm ở ranh giới cắt của Chunk $N$ sẽ luôn được lặp lại ở đầu Chunk $N+1$.
   * Loại bỏ hoàn toàn nguy cơ một câu điều kiện bị tách rời khỏi kết quả giải quyết.

3. **Bảo tồn cấu trúc ngữ cảnh Markdown (Markdown Header & Metadata Enrichment):**
   * Sử dụng cấu hình `MarkdownDocumentReaderConfig` để tự động bổ sung tiêu đề chương mục (`# Header`, `## Sub-header`) vào Metadata của từng Chunk.
   * Giúp Vector Search dễ dàng định vị các quy định bảo hành theo từng danh mục thiết bị cụ thể (ví dụ: *Quy định bảo hành > Điện thoại > Màn hình OLED*).

---

### 3. Mã nguồn Java đề xuất sau khi refactor:

```java
package com.retail.crm.service;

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

    // Cấu hình tối ưu cho tài liệu hướng dẫn quy trình nghiệp vụ CRM
    private static final int CHUNK_SIZE = 800;             // Đủ chứa trọn vẹn 1 quy trình/điều khoản nghiệp vụ
    private static final int MIN_CHUNK_SIZE_CHARS = 350;    // Tránh tạo các chunk rác quá ngắn
    private static final int MIN_CHUNK_LENGTH_TO_EMBED = 5; // Độ dài tối thiểu hợp lệ để tạo vector
    private static final int MAX_NUM_CHUNKS = 10000;        // Giới hạn an toàn số lượng chunk cho tài liệu lớn
    private static final boolean KEEP_SEPARATOR = true;     // Giữ nguyên ký tự ngắt để bảo toàn cú pháp Markdown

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
                .withHorizontalRuleCreateDocument(false) // Không tách file theo đường kẻ ngang để tránh mất ngữ cảnh
                .withIncludeCodeBlock(true)              // Giữ lại các khối code / bảng thông số kỹ thuật
                .withIncludeBlockquote(true)             // Giữ lại các lưu ý quan trọng trong blockquote
                .build();

        MarkdownDocumentReader reader = new MarkdownDocumentReader(resource, readerConfig);
        List<Document> rawDocs = reader.read();
        log.info("Đã đọc {} documents thô từ tài liệu nguồn.", rawDocs.size());

        // 2. Cấu hình TokenTextSplitter tối ưu:
        // - defaultChunkSize: 800 tokens (bao trọn vẹn ngữ cảnh điều khoản)
        // - minChunkSizeChars: 350 ký tự (ngăn chặn việc cắt xén quá vụn)
        // - minChunkLengthToEmbed: 5 (bỏ qua khoảng trắng hoặc ký tự rác)
        // - maxNumChunks: 10000 (hỗ trợ tài liệu dài 10,000+ từ)
        // - keepSeparator: true (giữ nguyên cấu trúc định dạng câu và tiêu đề)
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
```
