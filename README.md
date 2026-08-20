# Ex03 - Khắc phục lỗi chia nhỏ văn bản sai cách (Bad Chunking Strategy)

Tài liệu giải chi tiết và mã nguồn refactor được lưu trữ tại:
- [BAITAP3.md](file:///e:/AI%20Integration/Session07/Ex03/BAITAP3.md)
- [DocumentIngestionService.java](file:///e:/AI%20Integration/Session07/Ex03/src/main/java/com/ex03/service/DocumentIngestionService.java)
- [Ex03Application.java](file:///e:/AI%20Integration/Session07/Ex03/src/main/java/com/ex03/Ex03Application.java)
- [build.gradle](file:///e:/AI%20Integration/Session07/Ex03/build.gradle)

## Tóm tắt giải pháp:
1. **Lỗi `chunkSize = 100` tokens:** Quá nhỏ dẫn đến hiện tượng băm vụn ngữ cảnh (Context Fragmentation). Giải pháp: Nâng lên `800 tokens`.
2. **Lỗi `chunkOverlap = 0`:** Gây đứt gãy ngữ nghĩa tại ranh giới cắt (Boundary Cut Semantic Loss). Giải pháp: Cấu hình `minChunkSizeChars` và overlap hợp lý (~15-20%).
3. **Bảo toàn Markdown:** Sử dụng `MarkdownDocumentReaderConfig` để lưu giữ cấu trúc phân cấp, code block và blockquote vào Metadata.
