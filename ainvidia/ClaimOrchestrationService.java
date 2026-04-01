package com.example.back_end.service;

import com.example.back_end.config.AssurGoSystemPrompts;
import com.example.back_end.config.NvidiaModel;
import com.example.back_end.config.NvidiaProperties;
import com.example.back_end.dto.NvidiaRequest;
import com.example.back_end.dto.NvidiaResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * AssurGo Claim Orchestration Service
 *
 * Coordinates the three-agent pipeline:
 *   1. RAG-based Claim Analysis Agent  → determines coverage
 *   2. Vision / Damage Severity Agent  → analyzes damage image
 *   3. Orchestrator Agent              → final decision + indemnification
 *
 * Switch any model by changing the .model(NvidiaModel.XXX) call.
 */
@Service
public class ClaimOrchestrationService {

    private static final Logger log = LoggerFactory.getLogger(ClaimOrchestrationService.class);

    private final NvidiaAIService aiService;
    private final NvidiaPromptBuilder promptBuilder;
    private final NvidiaProperties props;

    public ClaimOrchestrationService(
            NvidiaAIService aiService,
            NvidiaPromptBuilder promptBuilder,
            NvidiaProperties props
    ) {
        this.aiService = aiService;
        this.promptBuilder = promptBuilder;
        this.props = props;
    }

    // ─────────────────────────────────────────────────────────────────────────
    // Main pipeline — call this from your ClaimService
    // ─────────────────────────────────────────────────────────────────────────

    /**
     * Runs the full 3-agent pipeline for a new claim.
     *
     * @param claimDescription   Free text description from the insured
     * @param claimType          e.g. "AUTO", "HABITATION", "SANTE"
     * @param contractSummary    Extracted key terms from the insured's contract
     * @param legalDocumentText  Relevant legal clauses for this claim type (from DB)
     * @param ragContext         Top retrieved chunks from RAG pipeline
     * @param imageBase64        Nullable — base64 damage image
     * @param imageMimeType      Nullable — e.g. "image/jpeg"
     * @param insuredId          User ID for audit trail
     * @return Final orchestrated NvidiaResponse
     */
    public NvidiaResponse processClaim(
            String claimDescription,
            String claimType,
            String contractSummary,
            String legalDocumentText,
            String ragContext,
            String imageBase64,
            String imageMimeType,
            String insuredId
    ) {
        long start = System.currentTimeMillis();
        log.info("[Orchestrator] Starting pipeline for insuredId={} claimType={}", insuredId, claimType);

        // ── Step 1: Claim Analysis Agent ──────────────────────────────────────
        NvidiaRequest claimReq = NvidiaRequest.builder()
                // ★ SWITCH MODEL HERE — e.g. NvidiaModel.KIMI_K2_5 for reasoning
                .model(props.getDefaultChatModel())
                .systemPrompt(AssurGoSystemPrompts.CLAIM_ANALYSIS)
                .userPrompt(claimDescription)
                .claimType(claimType)
                .contractSummary(contractSummary)
                .legalDocumentText(legalDocumentText)
                .ragContext(ragContext)
                .temperature(0.10)   // low temperature for deterministic legal analysis
                .maxTokens(2048)
                .build();

        // Inject structured prompt
        NvidiaRequest claimReqFull = NvidiaRequest.builder()
                .model(claimReq.getModel())
                .systemPrompt(AssurGoSystemPrompts.CLAIM_ANALYSIS)
                .userPrompt(promptBuilder.buildClaimAnalysisPrompt(claimReq))
                .temperature(0.10)
                .maxTokens(2048)
                .build();

        NvidiaResponse claimAnalysis = aiService.call(claimReqFull);
        log.info("[Orchestrator] Step 1 complete. model={} success={}", claimAnalysis.getModelUsed(), claimAnalysis.isSuccess());

        // ── Step 2: Image Damage Analysis Agent (optional) ────────────────────
        NvidiaResponse imageAnalysis = null;
        if (imageBase64 != null && !imageBase64.isBlank()) {
            NvidiaRequest imgRequest = NvidiaRequest.builder()
                    // ★ SWITCH VISION MODEL HERE
                    .model(props.getDefaultVisionModel())
                    .systemPrompt(AssurGoSystemPrompts.IMAGE_DAMAGE_ANALYSIS)
                    .userPrompt(promptBuilder.buildImageAnalysisPrompt(
                            NvidiaRequest.builder()
                                    .model(props.getDefaultVisionModel())
                                    .claimType(claimType)
                                    .userPrompt(claimDescription)
                                    .build()
                    ))
                    .imageBase64(imageBase64, imageMimeType)
                    .temperature(0.10)
                    .maxTokens(1024)
                    .build();

            imageAnalysis = aiService.call(imgRequest);
            log.info("[Orchestrator] Step 2 complete. model={} success={}", imageAnalysis.getModelUsed(), imageAnalysis.isSuccess());
        } else {
            log.info("[Orchestrator] Step 2 skipped — no image provided.");
        }

        // ── Step 3: Orchestrator / Final Decision Agent ───────────────────────
        String claimJson  = claimAnalysis.isSuccess() ? claimAnalysis.getContent() : "{}";
        String imageJson  = (imageAnalysis != null && imageAnalysis.isSuccess()) ? imageAnalysis.getContent() : null;

        NvidiaRequest orchReq = NvidiaRequest.builder()
                // ★ SWITCH ORCHESTRATOR MODEL HERE — reasoning models preferred
                .model(NvidiaModel.KIMI_K2_5)
                .systemPrompt(AssurGoSystemPrompts.ORCHESTRATOR)
                .userPrompt(promptBuilder.buildOrchestratorPrompt(claimJson, imageJson, claimType, insuredId))
                .temperature(0.05)  // very low — final decisions must be consistent
                .maxTokens(2048)
                .build();

        NvidiaResponse finalDecision = aiService.call(orchReq);
        long duration = System.currentTimeMillis() - start;
        log.info("[Orchestrator] Pipeline complete in {}ms. model={} success={}",
                duration, finalDecision.getModelUsed(), finalDecision.isSuccess());

        return finalDecision;
    }

    // ─────────────────────────────────────────────────────────────────────────
    // Single-agent helpers — use directly for quick calls
    // ─────────────────────────────────────────────────────────────────────────

    /** Quick text completion — just pick a model and send a prompt. */
    public NvidiaResponse quickChat(NvidiaModel model, String systemPrompt, String userMessage) {
        return aiService.call(NvidiaRequest.builder()
                .model(model)
                .systemPrompt(systemPrompt)
                .userPrompt(userMessage)
                .temperature(0.3)
                .build());
    }

    /** Quick image analysis — just pick a vision model. */
    public NvidiaResponse quickImageAnalysis(NvidiaModel model, String prompt, String base64, String mime) {
        return aiService.call(NvidiaRequest.builder()
                .model(model)
                .systemPrompt(AssurGoSystemPrompts.IMAGE_DAMAGE_ANALYSIS)
                .userPrompt(prompt)
                .imageBase64(base64, mime)
                .temperature(0.10)
                .build());
    }

    /** Get embedding vector for a text (for RAG indexing/retrieval). */
    public NvidiaResponse embed(String text) {
        return aiService.call(NvidiaRequest.builder()
                .model(NvidiaModel.EMBED_NV_EMBED_V2)
                .textToEmbed(text)
                .build());
    }

    /** Extract structured data from a scanned document. */
    public NvidiaResponse extractDocument(String base64Image, String mimeType) {
        return aiService.call(NvidiaRequest.builder()
                // ★ SWITCH DOCUMENT MODEL HERE
                .model(NvidiaModel.NEMOTRON_TABLE_STRUCTURE)
                .userPrompt("Extract all structured data from this insurance document.")
                .imageBase64(base64Image, mimeType)
                .build());
    }
}
