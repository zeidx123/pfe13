package com.example.back_end.controller;

import com.example.back_end.config.NvidiaModel;
import com.example.back_end.dto.NvidiaResponse;
import com.example.back_end.service.ClaimOrchestrationService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.Base64;

/**
 * REST controller exposing AssurGo's AI pipeline endpoints.
 *
 * POST /api/ai/analyze-claim        → full 3-agent pipeline
 * POST /api/ai/analyze-image        → image-only damage assessment
 * POST /api/ai/extract-document     → OCR / table extraction
 * POST /api/ai/embed                → get embedding vector for a text
 * POST /api/ai/chat                 → free-form chat with any model
 */
@RestController
@RequestMapping("/api/ai")
public class NvidiaAIController {

    private final ClaimOrchestrationService orchestrationService;

    public NvidiaAIController(ClaimOrchestrationService orchestrationService) {
        this.orchestrationService = orchestrationService;
    }

    // ── 1. Full claim pipeline ─────────────────────────────────────────────────
    @PostMapping("/analyze-claim")
    public ResponseEntity<NvidiaResponse> analyzeClaim(
            @RequestParam String claimDescription,
            @RequestParam String claimType,
            @RequestParam String contractSummary,
            @RequestParam String legalDocumentText,
            @RequestParam(required = false, defaultValue = "") String ragContext,
            @RequestParam(required = false) MultipartFile damageImage,
            @RequestParam String insuredId
    ) throws Exception {
        String imageBase64 = null;
        String imageMime = null;

        if (damageImage != null && !damageImage.isEmpty()) {
            imageBase64 = Base64.getEncoder().encodeToString(damageImage.getBytes());
            imageMime = damageImage.getContentType();
        }

        NvidiaResponse response = orchestrationService.processClaim(
                claimDescription, claimType, contractSummary,
                legalDocumentText, ragContext, imageBase64, imageMime, insuredId
        );

        return ResponseEntity.ok(response);
    }

    // ── 2. Image-only damage analysis ─────────────────────────────────────────
    @PostMapping("/analyze-image")
    public ResponseEntity<NvidiaResponse> analyzeImage(
            @RequestParam MultipartFile image,
            @RequestParam(required = false, defaultValue = "Analyze the damage in this image.") String prompt,
            // ★ Switch model via query param: ?model=LLAMA_3_2_11B_VISION
            @RequestParam(required = false, defaultValue = "LLAMA_3_2_90B_VISION") String model
    ) throws Exception {
        String base64 = Base64.getEncoder().encodeToString(image.getBytes());
        NvidiaModel nvidiaModel = NvidiaModel.valueOf(model);
        NvidiaResponse response = orchestrationService.quickImageAnalysis(nvidiaModel, prompt, base64, image.getContentType());
        return ResponseEntity.ok(response);
    }

    // ── 3. Document extraction ─────────────────────────────────────────────────
    @PostMapping("/extract-document")
    public ResponseEntity<NvidiaResponse> extractDocument(
            @RequestParam MultipartFile document
    ) throws Exception {
        String base64 = Base64.getEncoder().encodeToString(document.getBytes());
        NvidiaResponse response = orchestrationService.extractDocument(base64, document.getContentType());
        return ResponseEntity.ok(response);
    }

    // ── 4. Embedding ───────────────────────────────────────────────────────────
    @PostMapping("/embed")
    public ResponseEntity<NvidiaResponse> embed(@RequestParam String text) {
        return ResponseEntity.ok(orchestrationService.embed(text));
    }

    // ── 5. Free-form chat — lets you test any model quickly ───────────────────
    @PostMapping("/chat")
    public ResponseEntity<NvidiaResponse> chat(
            @RequestParam String message,
            @RequestParam(required = false, defaultValue = "") String systemPrompt,
            // ★ Switch model via query param: ?model=DEEPSEEK_R1
            @RequestParam(required = false, defaultValue = "MISTRAL_LARGE_3") String model
    ) {
        NvidiaModel nvidiaModel = NvidiaModel.valueOf(model);
        NvidiaResponse response = orchestrationService.quickChat(nvidiaModel, systemPrompt, message);
        return ResponseEntity.ok(response);
    }
}
