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
 * 1. RAG-based Claim Analysis Agent → determines coverage
 * 2. Vision / Damage Severity Agent → analyzes damage image
 * 3. Orchestrator Agent → final decision + indemnification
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
                        NvidiaProperties props) {
                this.aiService = aiService;
                this.promptBuilder = promptBuilder;
                this.props = props;
        }

        // ─────────────────────────────────────────────────────────────────────────
        // Main pipeline — full 3-agent claim analysis
        // ─────────────────────────────────────────────────────────────────────────

        public NvidiaResponse processClaim(
                        String claimDescription,
                        String claimType,
                        String contractSummary,
                        String legalDocumentText,
                        String ragContext,
                        String imageBase64,
                        String imageMimeType,
                        String insuredId) {
                long start = System.currentTimeMillis();
                log.info("[Orchestrator] Starting 3-agent pipeline (insuredId={}, type={})", insuredId, claimType);

                NvidiaModel chatModel = props.getDefaultChatModel();
                if (chatModel == null) {
                        log.error("[Orchestrator] Default chat model is NULL. Check properties.");
                        return NvidiaResponse.error("none", "Configuration error: default chat model not found", 500);
                }

                // ── Step 1: Claim Analysis Agent ──────────────────────────────────────
                log.info("[Orchestrator] Step 1: Analyzing claim text and coverage...");
                NvidiaRequest claimReq = NvidiaRequest.builder()
                                .model(chatModel)
                                .systemPrompt(AssurGoSystemPrompts.CLAIM_ANALYSIS)
                                .userPrompt(claimDescription)
                                .claimType(claimType)
                                .contractSummary(contractSummary)
                                .legalDocumentText(legalDocumentText)
                                .ragContext(ragContext)
                                .temperature(0.10)
                                .maxTokens(2048)
                                .build();

                NvidiaRequest claimReqFull = NvidiaRequest.builder()
                                .model(chatModel)
                                .systemPrompt(AssurGoSystemPrompts.CLAIM_ANALYSIS)
                                .userPrompt(promptBuilder.buildClaimAnalysisPrompt(claimReq))
                                .temperature(0.10)
                                .maxTokens(2048)
                                .build();

                NvidiaResponse claimAnalysis = aiService.call(claimReqFull);
                if (!claimAnalysis.isSuccess()) {
                        log.warn("[Orchestrator] Agent 1 failed: {}. Continuing with empty analysis.",
                                        claimAnalysis.getErrorMessage());
                }

                // ── Step 2: Image Damage Analysis Agent (optional) ────────────────────
                NvidiaResponse imageAnalysis = null;
                if (imageBase64 != null && !imageBase64.isBlank()) {
                        log.info("[Orchestrator] Step 2: Analyzing damage image...");
                        NvidiaModel visionModel = props.getDefaultVisionModel();

                        NvidiaRequest imgRequest = NvidiaRequest.builder()
                                        .model(visionModel)
                                        .systemPrompt(AssurGoSystemPrompts.IMAGE_DAMAGE_ANALYSIS)
                                        .userPrompt(promptBuilder.buildImageAnalysisPrompt(
                                                        NvidiaRequest.builder()
                                                                        .model(visionModel)
                                                                        .claimType(claimType)
                                                                        .userPrompt(claimDescription)
                                                                        .build()))
                                        .imageBase64(imageBase64, imageMimeType)
                                        .temperature(0.10)
                                        .maxTokens(1024)
                                        .build();

                        imageAnalysis = aiService.call(imgRequest);
                        if (!imageAnalysis.isSuccess()) {
                                log.warn("[Orchestrator] Agent 2 failed: {}. Continuing without image analysis.",
                                                imageAnalysis.getErrorMessage());
                        }
                }

                // ── Step 3: Orchestrator / Final Decision Agent ───────────────────────
                log.info("[Orchestrator] Step 3: Synthesizing final decision...");
                String claimJson = claimAnalysis.isSuccess() ? claimAnalysis.getContent() : "{}";
                String imageJson = (imageAnalysis != null && imageAnalysis.isSuccess()) ? imageAnalysis.getContent()
                                : "{}";

                NvidiaRequest orchReq = NvidiaRequest.builder()
                                .model(chatModel) // Use the same stable chat model for orchestration
                                .systemPrompt(AssurGoSystemPrompts.ORCHESTRATOR)
                                .userPrompt(promptBuilder.buildOrchestratorPrompt(claimJson, imageJson, claimType,
                                                insuredId))
                                .temperature(0.05)
                                .maxTokens(3000)
                                .build();

                NvidiaResponse finalDecision = aiService.call(orchReq);

                long duration = System.currentTimeMillis() - start;
                if (finalDecision.isSuccess()) {
                        log.info("[Orchestrator] Pipeline SUCCESS in {}ms", duration);
                } else {
                        log.error("[Orchestrator] Pipeline FAILED at final step: {}", finalDecision.getErrorMessage());
                }

                return finalDecision;
        }

        // ─────────────────────────────────────────────────────────────────────────
        // Single-agent helpers
        // ─────────────────────────────────────────────────────────────────────────

        /** Quick text chat with any model. */
        public NvidiaResponse quickChat(NvidiaModel model, String systemPrompt, String userMessage) {
                return aiService.call(NvidiaRequest.builder()
                                .model(model)
                                .systemPrompt(systemPrompt)
                                .userPrompt(userMessage)
                                .temperature(0.3)
                                .build());
        }

        /** Quick image-only damage analysis. */
        public NvidiaResponse quickImageAnalysis(NvidiaModel model, String prompt, String base64, String mime) {
                return aiService.call(NvidiaRequest.builder()
                                .model(model)
                                .systemPrompt(AssurGoSystemPrompts.IMAGE_DAMAGE_ANALYSIS)
                                .userPrompt(prompt)
                                .imageBase64(base64, mime)
                                .temperature(0.10)
                                .build());
        }

        /** Get embedding vector for a text. */
        public NvidiaResponse embed(String text) {
                return aiService.call(NvidiaRequest.builder()
                                .model(NvidiaModel.EMBED_NV_EMBED_V2)
                                .textToEmbed(text)
                                .build());
        }

        /** Extract structured data from a scanned document. */
        public NvidiaResponse extractDocument(String base64Image, String mimeType) {
                return aiService.call(NvidiaRequest.builder()
                                .model(NvidiaModel.NEMOTRON_TABLE_STRUCTURE)
                                .userPrompt("Extract all structured data from this insurance document.")
                                .imageBase64(base64Image, mimeType)
                                .build());
        }
}
