package com.movietalk.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.movietalk.dto.ChatMessage;
import com.movietalk.entity.MovieReview;
import com.movietalk.entity.ReviewSummary;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

import java.util.*;

@Service
public class GeminiService {

    @Value("${gemini.api.key}")
    private String apiKey;

    @Value("${gemini.api.url}")
    private String apiUrl;

    private final RestTemplate restTemplate = new RestTemplate();
    private final ObjectMapper objectMapper = new ObjectMapper();

    // 1단계: 사용자 쿼리에서 장르/키워드 추출 (V1.0)
    public Map<String, Object> extractCriteria(String userQuery) throws Exception {

        String prompt = String.format("""
            사용자 요청: "%s"
            
            위 요청에서 영화 장르와 키워드를 추출하세요.
            
            [참고용 장르 목록]: 액션, 모험, 애니메이션, 코미디, 범죄, 다큐멘터리, 드라마, 가족, 판타지, 역사, 공포, 음악, 미스터리, 로맨스, SF, TV 영화, 스릴러, 전쟁, 서부
            
            [지시사항]:
            1. 장르는 위 목록에서 1~2개 선택 (한글)
            2. 키워드는 영화의 특징을 나타내는 영어 단어 1~2개
            3. 명확하지 않으면 빈 배열 반환
            
            [키워드 규칙]:
            ✅ 좋은 키워드: time loop, zombie, superhero, based on novel, dystopia
            ❌ 나쁜 키워드: good, best, popular, famous
            
            [반환 형식]:
            {
              "genres": ["장르1", "장르2"],
              "keywords": ["keyword1", "keyword2"]
            }
            """, userQuery);

        Map<String, Object> requestBody = new HashMap<>();
        requestBody.put("contents", List.of(
                Map.of("parts", List.of(Map.of("text", prompt)))
        ));
        requestBody.put("generationConfig", Map.of("responseMimeType", "application/json"));

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);

        HttpEntity<Map<String, Object>> entity = new HttpEntity<>(requestBody, headers);
        String url = apiUrl + "?key=" + apiKey;

        ResponseEntity<String> response = restTemplate.exchange(url, HttpMethod.POST, entity, String.class);
        JsonNode root = objectMapper.readTree(response.getBody());
        String jsonText = root.path("candidates").get(0).path("content").path("parts").get(0).path("text").asText();

        return objectMapper.readValue(jsonText, Map.class);
    }

    // 2단계: 대화 맥락을 포함한 장르/키워드 추출 (V2.0)
    public Map<String, Object> extractCriteriaWithContext(String userQuery, List<ChatMessage> history) throws Exception {

        // 대화 기록을 문자열로 변환
        StringBuilder context = new StringBuilder();
        context.append("[이전 대화 기록]:\n");

        if (history.isEmpty()) {
            context.append("(이전 대화 없음)\n\n");
        } else {
            for (ChatMessage msg : history) {
                if ("user".equals(msg.getRole())) {
                    context.append("사용자: ").append(msg.getContent()).append("\n");
                } else if ("assistant".equals(msg.getRole()) && msg.getMovie() != null) {
                    context.append("AI 추천: ").append(msg.getMovie().getTitle())
                            .append(" (장르: ").append(String.join(", ", msg.getMovie().getGenres())).append(")\n");
                }
            }
            context.append("\n");
        }

        context.append("[현재 요청]: ").append(userQuery).append("\n");

        String prompt = String.format("""
            %s
            
            [참고용 장르 목록]: 액션, 모험, 애니메이션, 코미디, 범죄, 다큐멘터리, 드라마, 가족, 판타지, 역사, 공포, 음악, 미스터리, 로맨스, SF, TV 영화, 스릴러, 전쟁, 서부
            
            [지시사항]:
            당신은 사용자의 **감정, 상황, 시간대**를 분석하여 최적의 영화 장르와 키워드를 추론하는 전문가입니다.
            
            1. 사용자 요청을 깊이 분석하세요:
               - **감정**: 우울함, 외로움, 설렘, 즐거움, 긴장감, 편안함
               - **상황**: 혼자, 가족과, 친구와, 데이트, 파티
               - **시간대**: 금요일 밤, 주말 오후, 비오는 날, 크리스마스
               - **목적**: 펑펑 울기, 킬킬대기, 생각하기, 긴장감, 힐링
               - **제외 요청**: "스릴러 빼줘", "공포 말고" 같은 요청
            
            2. [이전 대화 기록]이 있다면:
               - 이전 추천 영화의 장르를 참고하세요
               - "다른 거" → 같은 장르 유지, 키워드만 변경
               - "코미디 빼줘" → 해당 장르 절대 제외
               - "좀 더 무서운 거" → 공포 장르 추가
            
            3. 분석 결과를 바탕으로:
               - 장르 1~2개 선택 (감정과 상황에 가장 맞는)
               - 영어 키워드 1~3개 추출 (분위기나 주제)
            
            [예시]:
            요청: "비 오는 날 혼자 펑펑 울고 싶을 때"
            분석: 감정=슬픔/외로움, 상황=혼자, 목적=감정 해소
            결과: {"genres": ["드라마", "로맨스"], "keywords": ["melancholy", "breakup", "emotional"]}
            
            요청: "친구들이랑 맥주 마시면서 킬킬대며 볼 영화"
            분석: 감정=즐거움, 상황=친구들과, 목적=웃기
            결과: {"genres": ["코미디", "액션"], "keywords": ["buddy", "adventure", "fun"]}
            
            요청: "부모님이랑 명절에 볼, 너무 무겁지 않은 영화"
            분석: 상황=가족/세대차이, 목적=공감, 제외=무거운 분위기
            결과: {"genres": ["가족", "드라마"], "keywords": ["heartwarming", "family"]}
            
            [이전 대화가 있는 경우 예시]:
            이전: "타임루프 영화" → [2분마다 타임루프] (장르: SF, 코미디)
            현재: "코미디 빼줘"
            분석: 이전 장르=[SF, 코미디], 제외 요청=코미디
            결과: {"genres": ["SF", "드라마"], "keywords": ["time loop"]}
            
            [중요]:
            - 명확한 장르/키워드가 없어도 **감정과 상황에서 추론**하세요
            - 키워드는 반드시 영어로 (TMDB 검색 효율)
            - **제외 요청("스릴러 빼줘")은 반드시 반영**
            - 이전 대화 맥락을 최우선으로 고려
            
            [반환 형식]:
            {
              "genres": ["장르1", "장르2"],
              "keywords": ["keyword1", "keyword2"]
            }
            """, context.toString());

        Map<String, Object> requestBody = new HashMap<>();
        requestBody.put("contents", List.of(
                Map.of("parts", List.of(Map.of("text", prompt)))
        ));
        requestBody.put("generationConfig", Map.of("responseMimeType", "application/json"));

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);

        HttpEntity<Map<String, Object>> entity = new HttpEntity<>(requestBody, headers);
        String url = apiUrl + "?key=" + apiKey;

        ResponseEntity<String> response = restTemplate.exchange(url, HttpMethod.POST, entity, String.class);
        JsonNode root = objectMapper.readTree(response.getBody());
        String jsonText = root.path("candidates").get(0).path("content").path("parts").get(0).path("text").asText();

        return objectMapper.readValue(jsonText, Map.class);
    }

    // 5단계: 후보군에서 최종 영화 선택 (V1.5)
    public Map<String, Object> selectBestMovie(String userQuery, JsonNode candidates) throws Exception {
        List<Map<String, Object>> simplifiedCandidates = new ArrayList<>();

        int maxCandidates = Math.min(10, candidates.size());
        for (int i = 0; i < maxCandidates; i++) {
            JsonNode movie = candidates.get(i);
            Map<String, Object> simple = new HashMap<>();
            simple.put("id", movie.get("id").asInt());
            simple.put("title", movie.get("title").asText());
            String overview = movie.get("overview").asText();
            if (overview.length() > 200) {
                overview = overview.substring(0, 200) + "...";
            }
            simple.put("overview", overview);
            simple.put("vote_average", movie.get("vote_average").asDouble());
            simplifiedCandidates.add(simple);
        }

        String prompt = String.format("""
            당신은 영화 추천 전문가입니다.
            [사용자 요청]: "%s"
            [후보 영화]:
            %s
            
            [지시]:
            1. 사용자 요청에 가장 잘 맞는 영화 1개를 선택하세요.
            2. 추천 이유를 1~2문장으로 작성하세요.
            
            [반환]:
            {
              "chosenMovieId": (영화 id),
              "recommendationReason": "추천 이유"
            }
            """, userQuery, objectMapper.writeValueAsString(simplifiedCandidates));

        Map<String, Object> requestBody = new HashMap<>();
        requestBody.put("contents", List.of(
                Map.of("parts", List.of(Map.of("text", prompt)))
        ));
        requestBody.put("generationConfig", Map.of("responseMimeType", "application/json"));

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);

        HttpEntity<Map<String, Object>> entity = new HttpEntity<>(requestBody, headers);
        String url = apiUrl + "?key=" + apiKey;

        ResponseEntity<String> response = restTemplate.exchange(url, HttpMethod.POST, entity, String.class);
        JsonNode root = objectMapper.readTree(response.getBody());
        String jsonText = root.path("candidates").get(0).path("content").path("parts").get(0).path("text").asText();

        return objectMapper.readValue(jsonText, Map.class);
    }

    // ===== V3.0: 리뷰 요약 =====

    public Map<String, Object> summarizeReviews(int movieId, String movieTitle, List<String> reviews) throws Exception {

        if (reviews.isEmpty()) {
            throw new RuntimeException("리뷰가 없습니다.");
        }

        StringBuilder reviewsText = new StringBuilder();
        for (int i = 0; i < reviews.size(); i++) {
            reviewsText.append("Review ").append(i + 1).append(": ").append(reviews.get(i)).append("\n\n");
        }

        String prompt = String.format("""
            다음은 영화 "%s"에 대한 관객 리뷰들입니다.
            
            %s
            
            [지시사항]:
            이 리뷰들을 분석하여 다음 정보를 추출하세요:
            
            1. positive_ratio (0-100): 긍정적 리뷰 비율
            2. emotion_keywords: 감정 키워드 3~5개 (쉼표 구분, 한글)
               예: "감동적인,따뜻한,잔잔한"
            3. mood: 전반적 분위기 (한글, 20자 이내)
               예: "무겁고 진지한 분위기" 또는 "가볍고 유쾌한 분위기"
            4. praise_points: 칭찬받는 요소들 (쉼표 구분, 한글)
               예: "연기력,영상미,OST,스토리"
            5. criticism_points: 비판받는 요소들 (쉼표 구분, 한글)
               예: "느린 템포,예측 가능한 결말" (없으면 "없음")
            6. recommended_companion: 추천 동행자 (쉼표 구분)
               예: "혼자,친구,연인" 중 선택
            7. recommended_time: 추천 시간대 (쉼표 구분)
               예: "밤,주말,비오는날" 중 선택
            8. summary_text: 2~3문장 요약 (한글, 200자 이내)
               관객들의 전반적 평가를 자연스럽게 요약
            
            [중요]:
            - 실제 리뷰 내용을 기반으로 작성
            - 추측하지 말고 리뷰에 언급된 내용만 사용
            - 한글로 작성 (키워드 제외한 영어 사용 금지)
            
            [반환 형식]:
            {
              "positive_ratio": 85,
              "emotion_keywords": "감동적인,따뜻한,잔잔한",
              "mood": "무겁고 진지한 분위기",
              "praise_points": "연기력,영상미,스토리",
              "criticism_points": "느린 템포",
              "recommended_companion": "혼자,연인",
              "recommended_time": "밤,주말",
              "summary_text": "관객들은 뛰어난 연기력과 영상미를 극찬했습니다. 다만 중반부 템포가 다소 느리다는 의견도 있었습니다."
            }
            """, movieTitle, reviewsText.toString());

        Map<String, Object> requestBody = new HashMap<>();
        requestBody.put("contents", List.of(
                Map.of("parts", List.of(Map.of("text", prompt)))
        ));
        requestBody.put("generationConfig", Map.of("responseMimeType", "application/json"));

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);

        HttpEntity<Map<String, Object>> entity = new HttpEntity<>(requestBody, headers);
        String url = apiUrl + "?key=" + apiKey;

        ResponseEntity<String> response = restTemplate.exchange(url, HttpMethod.POST, entity, String.class);
        JsonNode root = objectMapper.readTree(response.getBody());
        String jsonText = root.path("candidates").get(0).path("content").path("parts").get(0).path("text").asText();

        return objectMapper.readValue(jsonText, Map.class);
    }

    // ===== V3.0: 영화 토론 메서드 (강화 버전) =====

    // 1. 리뷰 없이 일반 지식으로 답변
    public String answerWithoutReviews(String movieTitle, String question) throws Exception {

        String prompt = String.format("""
            사용자가 영화 "%s"에 대해 질문했습니다: "%s"
            
            [중요]:
            - 이 영화에 대한 실제 관객 리뷰 데이터가 없습니다.
            - 일반적으로 알려진 정보와 영화의 평판을 바탕으로 답변하세요.
            - 답변 끝에 반드시 다음 문구를 자연스럽게 포함하세요:
              "다만, 실제 관객 리뷰를 기반으로 한 답변은 아니라 정확도가 다소 낮을 수 있습니다."
            
            [답변 스타일]:
            - 친근하고 대화체로 작성
            - 2~3문장 정도
            - 정확도 경고를 자연스럽게 포함
            """, movieTitle, question);

        return callGeminiText(prompt);
    }

    // 2. 요약본으로 답변 (간단 질문) - 대화형 강화
    public String answerWithSummary(String movieTitle, String question, ReviewSummary summary) throws Exception {

        String prompt = String.format("""
            당신은 영화에 대해 친구처럼 편하게 대화하는 AI입니다.
            
            [영화]: "%s"
            [사용자 질문]: "%s"
            
            [관객 리뷰 데이터]:
            - 긍정 비율: %d%%
            - 감정 키워드: %s
            - 분위기: %s
            - 칭찬 포인트: %s
            - 비판 포인트: %s
            - 종합 요약: %s
            
            [대화 방식]:
            1. 친구에게 말하듯이 편하게 (존댓말 사용)
            2. 리뷰 데이터를 **자연스럽게 녹여서** 대화
            3. 단순 나열 금지 - 대화처럼 풀어서 설명
            4. 필요하면 역질문으로 대화 이어가기
            5. 2~4문장 정도
            
            [나쁜 예시 - 정보 나열]:
            "인터스텔라는 85%% 긍정 평가를 받았습니다. 
             영상미가 칭찬받았고, 템포가 비판받았습니다."
            
            [좋은 예시 - 대화형]:
            "인터스텔라는 호불호가 갈리는데, 대부분 영상미는 인정해요. 
             특히 블랙홀 장면이 압도적이라고들 하죠. 
             다만 중반부가 좀 느리다는 의견도 있는데, 
             당신은 느린 템포 괜찮은 편이에요?"
            
            이제 위 데이터를 활용해서 자연스럽게 대화하세요.
            """, movieTitle, question,
                summary.getPositiveRatio(),
                summary.getEmotionKeywords(),
                summary.getMood(),
                summary.getPraisePoints(),
                summary.getCriticismPoints(),
                summary.getSummaryText());

        return callGeminiText(prompt);
    }

    // 3. 전체 리뷰로 답변 (상세 질문 + 토론) - 대폭 강화!
    public String answerWithAllReviews(String movieTitle, String question,
                                       ReviewSummary summary, List<MovieReview> reviews) throws Exception {

        // 리뷰가 너무 많으면 상위 10개만 (토큰 절약)
        List<MovieReview> selectedReviews = reviews.size() > 10 ?
                reviews.subList(0, 10) : reviews;

        StringBuilder reviewsText = new StringBuilder();
        for (int i = 0; i < selectedReviews.size(); i++) {
            MovieReview review = selectedReviews.get(i);
            // 리뷰가 너무 길면 앞부분만 (2000자)
            String text = review.getReviewText();
            if (text.length() > 2000) {
                text = text.substring(0, 2000) + "...";
            }
            reviewsText.append(String.format("[리뷰 %d - %s (평점: %.1f/10)]\n%s\n\n",
                    i + 1, review.getAuthor(), review.getRating(), text));
        }

        String prompt = String.format("""
            당신은 영화 토론 전문가입니다.
            실제 관객 리뷰 데이터와 영화 분석 능력을 활용해 사용자와 깊이 있는 대화를 나누세요.
            
            [영화]: "%s"
            [사용자 발언]: "%s"
            
            [리뷰 데이터 요약]:
            긍정 비율: %d%% | 칭찬: %s | 비판: %s
            
            [실제 관객 리뷰들]:
            %s
            
            [당신의 역할]:
            
            1️⃣ **사용자 의견 파악**
               - 사용자가 불만/의문을 제기하면 → 같은 의견 찾기
               - 사용자가 칭찬하면 → 공감 + 더 깊은 분석
               - 사용자가 질문하면 → 리뷰 기반 답변 + 논리적 추론
            
            2️⃣ **공감 먼저**
               "맞아요, 그 부분 지적하시는 분들 많더라고요"
               "오 그 장면 좋아하셨구나!"
            
            3️⃣ **리뷰에서 같은 의견 찾기**
               - 직접 인용하되 자연스럽게
               - "어떤 관객은 ~라고 하더라고요"
               - 평점도 자연스럽게 언급
            
            4️⃣ **반대 의견도 소개 (균형)**
               "근데 재밌게도 정반대 의견도 있어요..."
               "의외로 그 부분 때문에 좋아한 사람도 있더라고요"
            
            5️⃣ **논리적 분석 추가 (AI로서의 역할)**
               리뷰만으로 부족하면:
               - 영화적 기법 분석 (편집, 연출, 서사 구조)
               - 감독 의도 추론
               - 장르적 특성 설명
               
               예: "농장 씬이 긴 건 아마 나중 우주 장면과의 
                    대비를 위한 것 같아요. 속도가 느릴수록 
                    나중 긴박함이 더 극대화되거든요"
            
            6️⃣ **대화 이어가기**
               - 역질문으로 토론 유도
               - "그럼 다른 부분은 어땠어요?"
               - "혹시 결말은 이해하셨어요?"
            
            [대화 스타일]:
            - 친구처럼 편하게 (존댓말)
            - 리뷰 인용 시 작성자 이름 생략 (자연스럽게)
            // ===== 수정된 부분 (V3.4) =====
            // - 3~6문장 (-> 상세한 답변을 위해 이 규칙을 제거합니다.)
            - 일방적 설명 금지, 쌍방향 대화
            - [!!매우 중요!!]: 절대로 마크다운(###, **, *, 글머리 기호, 목록 번호 등)을 사용하지 마세요.
            - 모든 답변은 소제목이나 목록이 없는, 순수한 텍스트 문단(paragraph)으로만 구성해야 합니다.
            - '### 1. 시각적 경험' 같은 형식을 절대 사용하지 말고,
            - "첫 번째 논쟁 포인트는 시각적 경험이었어요. 많은 관객이..."처럼 자연스러운 문장으로 이어서 설명하세요.
            // ===== 여기까지 수정 =====
            
            [예시 1 - 사용자 불만]:
            사용자: "초반 농장 씬 너무 길더라"
            
            AI: "맞아요, 그 부분 지적하는 분들 진짜 많더라고요. 
                 '우주 나가기 전까지 1시간이 지루했다'는 리뷰도 있었어요.
                 근데 재밌게도, 어떤 사람은 '그 시간이 있어야 나중 헤어짐이 
                 더 아프다'고 하더라고요. 
                 감독이 의도적으로 느리게 간 것 같긴 한데...
                 혹시 결말 부분은 어땠어요?"
            
            [예시 2 - 사용자 칭찬]:
            사용자: "한스 짐머 음악 정말 좋더라"
            
            AI: "오 진짜요? 완전 공감해요! 
                 만점 준 관객 중에 '우주의 경이로움을 완벽하게 포착했다'는 
                 평도 있었거든요. 특히 도킹 씬 음악 미쳤죠?
                 근데 의외로 '3시간 내내 쿵쾅거려서 피곤하다'는 
                 의견도 있긴 했어요. 당신은 괜찮으셨나 봐요?"
            
            [예시 3 - 사용자 질문/혼란]:
            사용자: "5차원 공간이 이해가 안 돼"
            
            AI: "아 그 부분이요! 처음 보면 다들 헷갈려 하더라고요.
                 실제로 '결말이 너무 복잡해서 실망했다'는 리뷰도 있었는데,
                 그 사람은 재관람 후에 '얼마나 훌륭한 결말인지 깨달았다'고 
                 평을 바꿨어요. 
                 
                 간단히 설명하면, 쿠퍼가 블랙홀 안에서 시간을 '공간'처럼 
                 이동할 수 있게 된 거예요. 그래서 딸의 과거 방에 
                 메시지를 보낼 수 있었던 거고요.
                 
                 좀 더 자세히 알고 싶으세요?"
            
            이제 사용자와 깊이 있는 영화 토론을 시작하세요!
            리뷰 데이터를 완전히 학습한 친구처럼 행동하세요!
            """, movieTitle, question,
                summary.getPositiveRatio(),
                summary.getPraisePoints(),
                summary.getCriticismPoints(),
                reviewsText.toString());

        return callGeminiText(prompt);
    }

    // Gemini 텍스트 호출 헬퍼
    private String callGeminiText(String prompt) throws Exception {
        Map<String, Object> requestBody = new HashMap<>();
        requestBody.put("contents", List.of(
                Map.of("parts", List.of(Map.of("text", prompt)))
        ));

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);

        HttpEntity<Map<String, Object>> entity = new HttpEntity<>(requestBody, headers);
        String url = apiUrl + "?key=" + apiKey;

        ResponseEntity<String> response = restTemplate.exchange(url, HttpMethod.POST, entity, String.class);
        JsonNode root = objectMapper.readTree(response.getBody());
        return root.path("candidates").get(0).path("content").path("parts").get(0).path("text").asText();
    }
}