package com.example.back_end.service;

import com.example.back_end.dto.NvidiaRequest;
import org.springframework.stereotype.Component;

/**
 * Builds the final user-facing prompt by injecting RAG context,
 * contract summaries, legal documents, and claim metadata into
 * a structured template that the LLM can reliably parse.
 */
@Component
public class NvidiaPromptBuilder {

    /**
     * Builds the full user message for the CLAIM_ANALYSIS agent.
     * The system prompt is set separately in NvidiaRequest; this builds the user turn.
     */
    public String buildClaimAnalysisPrompt(NvidiaRequest req) {
        StringBuilder sb = new StringBuilder();

        sb.append("=== CLAIM TYPE ===\n");
        sb.append(req.getClaimType() != null ? req.getClaimType() : "UNSPECIFIED").append("\n\n");

        if (req.getContractSummary() != null && !req.getContractSummary().isBlank()) {
            sb.append("=== INSURED'S CONTRACT SUMMARY ===\n");
            sb.append(req.getContractSummary()).append("\n\n");
        }

        if (req.getLegalDocumentText() != null && !req.getLegalDocumentText().isBlank()) {
            sb.append("=== APPLICABLE LEGAL FRAMEWORK ===\n");
            sb.append(req.getLegalDocumentText()).append("\n\n");
        }

        if (req.getRagContext() != null && !req.getRagContext().isBlank()) {
            sb.append("=== MOST RELEVANT RETRIEVED PASSAGES (RAG) ===\n");
            sb.append(req.getRagContext()).append("\n\n");
        }

        sb.append("=== INSURED'S CLAIM DECLARATION ===\n");
        sb.append(req.getUserPrompt() != null ? req.getUserPrompt() : "No description provided.");

        sb.append("\n\n---\n");
        sb.append("Based on ALL the above information, produce your JSON analysis now.");

        return sb.toString();
    }

    /**
     * Builds the user message for the IMAGE_DAMAGE_ANALYSIS agent.
     * The image itself is attached separately as base64 in the API payload.
     */
    public String buildImageAnalysisPrompt(NvidiaRequest req) {
        StringBuilder sb = new StringBuilder();

        sb.append("Please analyze the damage visible in the attached image.\n\n");

        sb.append("Claim context:\n");
        sb.append("- Claim type: ").append(req.getClaimType() != null ? req.getClaimType() : "UNSPECIFIED").append("\n");

        if (req.getUserPrompt() != null && !req.getUserPrompt().isBlank()) {
            sb.append("- Insured's description: ").append(req.getUserPrompt()).append("\n");
        }

        sb.append("\nProvide your damage severity assessment as a JSON object per your instructions.");

        return sb.toString();
    }

    /**
     * Builds the orchestrator prompt combining agent outputs.
     */
    public String buildOrchestratorPrompt(
            String claimAnalysisJson,
            String imageAnalysisJson,
            String claimType,
            String insuredId
    ) {
        return "=== CLAIM METADATA ===\n" +
               "Claim type: " + claimType + "\n" +
               "Insured ID: " + insuredId + "\n\n" +
               "=== CLAIM ANALYSIS AGENT OUTPUT ===\n" +
               claimAnalysisJson + "\n\n" +
               "=== IMAGE ANALYSIS AGENT OUTPUT ===\n" +
               (imageAnalysisJson != null ? imageAnalysisJson : "{\"severityLevel\":\"UNKNOWN\",\"confidenceScore\":0.0}") +
               "\n\n---\n" +
               "Synthesize both results and produce the final orchestration JSON decision now.";
    }

    /**
     * Builds the RAG ranker prompt.
     */
    public String buildRagRankerPrompt(String claimDescription, String[] chunks) {
        StringBuilder sb = new StringBuilder();
        sb.append("CLAIM DESCRIPTION:\n").append(claimDescription).append("\n\n");
        sb.append("CANDIDATE CHUNKS:\n");
        for (int i = 0; i < chunks.length; i++) {
            sb.append("[").append(i).append("] ").append(chunks[i]).append("\n\n");
        }
        sb.append("Rank the chunks by relevance to answering the coverage question for this claim.");
        return sb.toString();
    }
}
