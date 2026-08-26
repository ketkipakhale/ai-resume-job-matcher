package com.example.aimatcher.ai;

import com.example.aimatcher.exception.AiServiceException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.Mockito;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.ai.embedding.EmbeddingModel;

import java.util.Arrays;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class EmbeddingServiceTest {

    private static final String RESUME = "Developed backend services using Spring Boot.";
    private static final String JOB = "Experience developing Java Spring REST services.";

    @Mock
    private EmbeddingModel embeddingModel;

    @org.mockito.InjectMocks
    private SpringAiEmbeddingService embeddingService;

    @Test
    @DisplayName("Returns the vector produced by the model")
    void embedsSingleText() {
        when(embeddingModel.embed(anyString())).thenReturn(new float[]{0.1f, 0.2f, 0.3f});

        float[] vector = embeddingService.embed(RESUME);

        assertThat(vector).containsExactly(0.1f, 0.2f, 0.3f);
    }

    @Test
    @DisplayName("Embeds the resume and the job in a single batched request")
    void embedsPairInOneCall() {
        when(embeddingModel.embed(anyList())).thenReturn(List.of(
                new float[]{1f, 0f, 0f},
                new float[]{0f, 1f, 0f}));

        float[][] pair = embeddingService.embedPair(RESUME, JOB);

        assertThat(pair).hasDimensions(2, 3);
        assertThat(pair[0]).containsExactly(1f, 0f, 0f);
        assertThat(pair[1]).containsExactly(0f, 1f, 0f);

        // One round trip, not two.
        verify(embeddingModel).embed(anyList());
        verify(embeddingModel, never()).embed(anyString());
    }

    @Test
    @DisplayName("Sends both texts to the model in resume-then-job order")
    void sendsBothTextsInOrder() {
        when(embeddingModel.embed(anyList())).thenReturn(List.of(
                new float[]{1f, 0f}, new float[]{0f, 1f}));

        embeddingService.embedPair(RESUME, JOB);

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<String>> captor = ArgumentCaptor.forClass(List.class);
        verify(embeddingModel).embed(captor.capture());

        assertThat(captor.getValue()).containsExactly(RESUME, JOB);
    }

    @Test
    @DisplayName("Blank input is rejected before any embedding call is made")
    void rejectsBlankInput() {
        assertThatThrownBy(() -> embeddingService.embed("   "))
                .isInstanceOf(AiServiceException.class)
                .hasMessageContaining("no text");

        assertThatThrownBy(() -> embeddingService.embed(null))
                .isInstanceOf(AiServiceException.class);

        verify(embeddingModel, never()).embed(anyString());
    }

    @Test
    @DisplayName("An empty vector from the model is treated as a failure")
    void rejectsEmptyVector() {
        when(embeddingModel.embed(anyString())).thenReturn(new float[0]);

        assertThatThrownBy(() -> embeddingService.embed(RESUME))
                .isInstanceOf(AiServiceException.class)
                .hasMessageContaining("empty embedding");
    }

    @Test
    @DisplayName("Vectors of differing sizes are rejected, since they cannot be compared")
    void rejectsMismatchedDimensions() {
        when(embeddingModel.embed(anyList())).thenReturn(List.of(
                new float[]{1f, 0f, 0f},
                new float[]{0f, 1f}));

        assertThatThrownBy(() -> embeddingService.embedPair(RESUME, JOB))
                .isInstanceOf(AiServiceException.class)
                .hasMessageContaining("different sizes");
    }

    @Test
    @DisplayName("A provider failure surfaces as AiServiceException with no key detail leaked")
    void providerFailureIsWrapped() {
        when(embeddingModel.embed(anyList()))
                .thenThrow(new RuntimeException("401 Unauthorized: bad key sk-live-abc123"));

        assertThatThrownBy(() -> embeddingService.embedPair(RESUME, JOB))
                .isInstanceOf(AiServiceException.class)
                .hasMessageNotContainingAny("sk-", "401", "Unauthorized");
    }

    @Test
    @DisplayName("Oversized text is truncated before being sent")
    void truncatesLongInput() {
        when(embeddingModel.embed(anyString())).thenReturn(new float[]{0.5f});

        char[] filler = new char[20_000];
        Arrays.fill(filler, 'x');
        embeddingService.embed(new String(filler));

        ArgumentCaptor<String> captor = ArgumentCaptor.forClass(String.class);
        verify(embeddingModel).embed(captor.capture());

        assertThat(captor.getValue().length()).isEqualTo(8_000);
    }

    @Test
    @DisplayName("An unexpected number of vectors is treated as a failure")
    void rejectsWrongVectorCount() {
        when(embeddingModel.embed(anyList())).thenReturn(List.of(new float[]{1f, 0f}));

        assertThatThrownBy(() -> embeddingService.embedPair(RESUME, JOB))
                .isInstanceOf(AiServiceException.class)
                .hasMessageContaining("unexpected number");

        Mockito.verifyNoMoreInteractions(embeddingModel);
    }
}
