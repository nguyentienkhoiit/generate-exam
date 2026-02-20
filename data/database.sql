-- ========================================
-- 1. BẢNG LƯU TRỮ PDF ĐÃ UPLOAD VÀ TRÍCH XUẤT
-- ========================================
CREATE TABLE pdf_documents (
    -- 🔑 Khóa chính
                               id UUID PRIMARY KEY DEFAULT gen_random_uuid(),

    -- 📄 Metadata file
                               filename VARCHAR(255) NOT NULL,                          -- Tên file gốc khi user upload (vd: "de_thi_mau.pdf")
                               file_path VARCHAR(512) NOT NULL,                         -- Đường dẫn vật lý: S3 bucket URL hoặc local path

    -- 📝 Nội dung trích xuất
                               extracted_text TEXT NOT NULL,                            -- Toàn bộ text đã OCR/extract từ PDF (dùng làm context cho LLM)
                               page_count SMALLINT NOT NULL,                            -- Tổng số trang của PDF (dùng validate + hiển thị UI)

    -- 🌐 Ngôn ngữ phân tích
                               language VARCHAR(10) DEFAULT 'en'
                                   CHECK (language IN ('en', 'vi', 'mixed')),           -- Phát hiện tự động: 'en'=tiếng Anh, 'vi'=tiếng Việt, 'mixed'=hỗn hợp

    -- ⏱️ Timeline xử lý
    uploaded_at TIMESTAMPTZ DEFAULT NOW(),                   -- Thời điểm user upload file
    processed_at TIMESTAMPTZ,                                -- Thời điểm hoàn tất trích xuất text (NULL = đang chờ xử lý)

    -- 📌 Ghi chú: Dùng processed_at IS NULL để build processing queue
);

CREATE INDEX idx_pdf_uploaded ON pdf_documents(uploaded_at DESC);
CREATE INDEX idx_pdf_processed ON pdf_documents(processed_at) WHERE processed_at IS NULL;  -- Index cho job queue


-- ========================================
-- 2. TEMPLATE PROMPT DÀNH CHO LLM
-- ========================================
CREATE TABLE prompt_templates (
    -- 🔑 Khóa chính
                                  id UUID PRIMARY KEY DEFAULT gen_random_uuid(),

    -- 🌐 Đa ngôn ngữ (UI hiển thị)
                                  name_vi VARCHAR(100) NOT NULL,                           -- Tên template tiếng Việt (vd: "Đề trắc nghiệm tổng hợp")
                                  name_en VARCHAR(100) NOT NULL,                           -- Tên template tiếng Anh (dành cho admin quốc tế)
                                  description_vi TEXT,                                     -- Mô tả chi tiết tiếng Việt (hướng dẫn sử dụng)
                                  description_en TEXT,                                     -- Mô tả chi tiết tiếng Anh

    -- 🤖 Cấu hình LLM
                                  template_text TEXT NOT NULL,                             -- Prompt base có placeholder {context}, {num_questions},...
                                  output_format TEXT NOT NULL,                             -- JSON Schema mong muốn từ LLM (dùng validate response)
                                  llm_model VARCHAR(50) DEFAULT 'gpt-4o-mini',             -- Model đề xuất cho template này

    -- ⚙️ Quản trị
                                  is_active BOOLEAN DEFAULT TRUE,                          -- Bật/tắt template (soft delete thay vì xóa vật lý)
                                  created_at TIMESTAMPTZ DEFAULT NOW()
);

CREATE INDEX idx_template_active ON prompt_templates(is_active) WHERE is_active = TRUE;


-- ========================================
-- 3. LỊCH SỬ GỌI LLM ĐỂ SINH ĐỀ THI
-- ========================================
CREATE TABLE exam_generations (
    -- 🔑 Khóa chính
                                  id UUID PRIMARY KEY DEFAULT gen_random_uuid(),

    -- 🔗 Quan hệ nguồn dữ liệu
                                  pdf_id UUID NOT NULL REFERENCES pdf_documents(id) ON DELETE CASCADE,      -- PDF làm context cho đề thi
                                  template_id UUID NOT NULL REFERENCES prompt_templates(id) ON DELETE CASCADE, -- Template được sử dụng

    -- ⚙️ Cấu hình người dùng chọn (trước khi gọi LLM)
                                  total_questions SMALLINT NOT NULL
                                      CHECK (total_questions BETWEEN 5 AND 100),                             -- Tổng số câu hỏi mong muốn
                                  question_type_distribution JSONB NOT NULL,                                 -- Phân bố loại: {"reading":10, "grammar":5,...}
                                  difficulty_distribution JSONB NOT NULL,                                    -- Phân bố độ khó (%): {"easy":30, "medium":50,...}
                                  explanation_language VARCHAR(10) DEFAULT 'vi'
                                      CHECK (explanation_language IN ('vi', 'en')),                          -- Ngôn ngữ giải thích đáp án

    -- 🤖 Prompt & Response thực tế (audit trail)
                                  rendered_prompt TEXT NOT NULL,                                             -- Prompt đầy đủ sau khi thay thế placeholder
                                  llm_response TEXT NOT NULL,                                                -- Raw JSON response từ LLM (lưu nguyên để debug)
                                  llm_model VARCHAR(50) NOT NULL,                                            -- Model thực tế được gọi (có thể khác template)

    -- 📊 Kết quả xử lý
                                  status VARCHAR(20) NOT NULL
                                      CHECK (status IN ('pending', 'completed', 'failed', 'parsing_error')), -- 'parsing_error': LLM trả JSON hợp lệ nhưng không match schema
                                  error_message TEXT,                                                        -- Chi tiết lỗi (nếu status = failed/parsing_error)
                                  duration_ms INTEGER,                                                       -- Thời gian xử lý (ms) - dùng monitoring performance

    -- ⏱️ Timeline
                                  generated_at TIMESTAMPTZ DEFAULT NOW()
);

CREATE INDEX idx_generation_pdf ON exam_generations(pdf_id);
CREATE INDEX idx_generation_status ON exam_generations(status, generated_at);
CREATE INDEX idx_generation_pending ON exam_generations(status) WHERE status = 'pending';  -- Index cho worker poll job


-- ========================================
-- 4. ĐỀ THI ĐÃ ĐƯỢC PARSE THÀNH CÔNG
-- ========================================
CREATE TABLE generated_exams (
    -- 🔑 Khóa chính + quan hệ 1-1 với generation
                                 id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
                                 generation_id UUID NOT NULL UNIQUE REFERENCES exam_generations(id) ON DELETE CASCADE,

    -- 📋 Metadata đề thi (hiển thị cho user)
                                 title VARCHAR(255) NOT NULL DEFAULT 'Đề trắc nghiệm tiếng Anh',           -- Tiêu đề đề thi (có thể edit sau khi sinh)
                                 total_questions SMALLINT NOT NULL,                                         -- Tổng số câu thực tế (có thể khác config ban đầu)
                                 time_limit_minutes SMALLINT DEFAULT 45,                                    -- Thời gian làm bài đề xuất (phút)

    -- 📊 Phân bố thực tế (sau khi parse LLM response)
                                 actual_question_types JSONB,                                               -- Phân bố loại câu hỏi thực tế sinh được
                                 actual_difficulties JSONB,                                                 -- Phân bố độ khó thực tế (đếm số lượng, không phải %)

    -- 🌐 Ngôn ngữ
                                 explanation_language VARCHAR(10) DEFAULT 'vi',                             -- Ngôn ngữ giải thích trong đề thi này

    -- ⏱️ Thời gian tạo
                                 created_at TIMESTAMPTZ DEFAULT NOW()

    -- 📌 Ghi chú: Quan hệ 1-1 với exam_generations giúp:
    --   • Tách biệt raw LLM response (debug) và parsed data (production)
    --   • Dễ dàng rebuild parsed data nếu fix parser bug mà không gọi lại LLM
);

CREATE INDEX idx_exam_generation ON generated_exams(generation_id);
CREATE INDEX idx_exam_created ON generated_exams(created_at DESC);


-- ========================================
-- 5. CÂU HỎI CHI TIẾT TRONG ĐỀ THI
-- ========================================
CREATE TABLE exam_questions (
    -- 🔑 Khóa chính
                                id UUID PRIMARY KEY DEFAULT gen_random_uuid(),

    -- 🔗 Quan hệ với đề thi
                                exam_id UUID NOT NULL REFERENCES generated_exams(id) ON DELETE CASCADE,
                                question_number SMALLINT NOT NULL CHECK (question_number > 0),             -- Thứ tự câu hỏi trong đề (1,2,3...)

    -- ❓ Nội dung câu hỏi
                                question_text TEXT NOT NULL,                                               -- Văn bản câu hỏi (có thể kèm hình ảnh dạng base64/markdown)
                                question_type VARCHAR(30) NOT NULL
                                    CHECK (question_type IN ('reading', 'grammar', 'vocabulary', 'listening')), -- Loại câu hỏi (dùng phân tích thống kê)
                                difficulty VARCHAR(20) NOT NULL
                                    CHECK (difficulty IN ('easy', 'medium', 'hard')),                      -- Độ khó (dùng adaptive learning sau này)

    -- ✅ 4 đáp án cố định (design tối ưu cho trắc nghiệm A/B/C/D)
                                option_a TEXT NOT NULL,                                                    -- Đáp án A
                                option_b TEXT NOT NULL,                                                    -- Đáp án B
                                option_c TEXT NOT NULL,                                                    -- Đáp án C
                                option_d TEXT NOT NULL,                                                    -- Đáp án D
                                correct_answer CHAR(1) NOT NULL
                                    CHECK (correct_answer IN ('A', 'B', 'C', 'D')),                        -- Đáp án đúng (luôn là 1 ký tự A/B/C/D)

    -- 💡 Giải thích chi tiết (học tập hiệu quả)
                                explanation TEXT NOT NULL,                                                 -- Giải thích TẠI SAO đáp án đúng
                                explanation_wrong_a TEXT,                                                  -- Giải thích TẠI SAO A sai (optional - nâng cao trải nghiệm)
                                explanation_wrong_b TEXT,
                                explanation_wrong_c TEXT,
                                explanation_wrong_d TEXT,

    -- 🔍 Traceability về nguồn PDF gốc
                                source_page_number SMALLINT,                                               -- Số trang PDF gốc sinh ra câu hỏi này
                                source_excerpt TEXT,                                                       -- Đoạn text gốc trong PDF được dùng làm context

    -- 📊 Metadata bổ sung
                                marks DECIMAL(3,2) DEFAULT 1.00,                                           -- Điểm số cho câu hỏi (hỗ trợ weighted scoring sau này)
                                created_at TIMESTAMPTZ DEFAULT NOW(),

    -- ⚠️ Ràng buộc uniqueness
                                UNIQUE(exam_id, question_number)

    -- 📌 Ghi chú design:
    --   • 4 đáp án trong cùng table (denormalized) → query nhanh, không cần JOIN
    --   • explanation_wrong_* optional → linh hoạt cho template prompt (có template không yêu cầu giải thích đáp án sai)
);

CREATE INDEX idx_question_exam_order ON exam_questions(exam_id, question_number);
CREATE INDEX idx_question_type ON exam_questions(question_type);
CREATE INDEX idx_question_difficulty ON exam_questions(difficulty);
CREATE INDEX idx_question_source ON exam_questions(source_page_number) WHERE source_page_number IS NOT NULL;


-- ========================================
-- 6. LOG CHI TIẾT XỬ LÝ (AUDIT TRAIL)
-- ========================================
CREATE TABLE generation_logs (
    -- 🔑 Khóa chính
                                 id UUID PRIMARY KEY DEFAULT gen_random_uuid(),

    -- 🔗 Quan hệ với generation
                                 generation_id UUID NOT NULL REFERENCES exam_generations(id) ON DELETE CASCADE,

    -- 📝 Nội dung log
                                 log_type VARCHAR(20) NOT NULL
                                     CHECK (log_type IN ('request', 'response', 'error', 'retry')),        -- Loại log: request gửi LLM / response nhận về / lỗi / retry
                                 log_content TEXT NOT NULL,                                                 -- Nội dung chi tiết (có thể là JSON, stack trace,...)

    -- ⏱️ Thời gian ghi log
                                 created_at TIMESTAMPTZ DEFAULT NOW()

    -- 📌 Ghi chú: Dùng riêng table để:
    --   • Không làm phình table exam_generations
    --   • Dễ xóa log cũ theo policy (vd: giữ 30 ngày) mà không ảnh hưởng dữ liệu chính
);

CREATE INDEX idx_log_generation ON generation_logs(generation_id, created_at);
CREATE INDEX idx_log_type ON generation_logs(log_type, created_at);