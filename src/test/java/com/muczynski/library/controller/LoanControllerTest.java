/*
 * (c) Copyright 2025 by Muczynski
 */
package com.muczynski.library.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.muczynski.library.dto.CheckoutCardTranscriptionDto;
import com.muczynski.library.dto.LoanDto;
import com.muczynski.library.dto.TitleLoanedDto;
import com.muczynski.library.exception.ResourceNotFoundException;
import com.muczynski.library.service.CheckoutCardTranscriptionService;
import com.muczynski.library.service.LoanService;
import com.muczynski.library.service.UserService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

/**
 * API Integration Tests for LoanController
 *
 * Tests REST endpoints with actual HTTP requests according to backend-development-requirements.md
 * Each endpoint should have:
 * - One test for successful request (2xx status)
 * - One test for unauthorized access (401/403 status)
 * - One test for invalid input (400 status) where applicable
 *
 * Tests cover both librarian and regular user scenarios for new authorization model
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class LoanControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private LoanService loanService;

    @MockitoBean
    private UserService userService;

    @MockitoBean
    private CheckoutCardTranscriptionService checkoutCardTranscriptionService;

    @Autowired
    private ObjectMapper objectMapper;

    // ==================== GET /api/loans/title-loaned Tests ====================

    @Test
    void testGetTitleLoaned_Success_Unauthenticated() throws Exception {
        when(loanService.getTitleLoaned(1L)).thenReturn(new TitleLoanedDto(1L, "Initial Book", true));

        mockMvc.perform(get("/api/loans/title-loaned").param("bookId", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.bookId").value(1L))
                .andExpect(jsonPath("$.title").value("Initial Book"))
                .andExpect(jsonPath("$.loaned").value(true));
    }

    @Test
    @WithMockUser(username = "1", authorities = "USER")
    void testGetTitleLoaned_Success_AsRegularUser() throws Exception {
        when(loanService.getTitleLoaned(2L)).thenReturn(new TitleLoanedDto(2L, "Available Book", false));

        mockMvc.perform(get("/api/loans/title-loaned").param("bookId", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.loaned").value(false));
    }

    @Test
    void testGetTitleLoaned_MissingBookId() throws Exception {
        mockMvc.perform(get("/api/loans/title-loaned"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void testGetTitleLoaned_NotFound() throws Exception {
        when(loanService.getTitleLoaned(999L)).thenThrow(new ResourceNotFoundException("Title", 999L));

        mockMvc.perform(get("/api/loans/title-loaned").param("bookId", "999"))
                .andExpect(status().isNotFound());
    }

    // ==================== POST /api/loans/checkout Tests ====================

    @Test
    @WithMockUser(authorities = "LIBRARIAN")
    void testCheckoutBook_Success_AsLibrarian() throws Exception {
        LoanDto inputDto = new LoanDto();
        inputDto.setBookId(1L);
        inputDto.setUserId(1L);
        LoanDto returnedDto = new LoanDto();
        returnedDto.setId(1L);
        returnedDto.setBookId(1L);
        returnedDto.setUserId(1L);
        when(loanService.checkoutBook(any(LoanDto.class))).thenReturn(returnedDto);

        mockMvc.perform(post("/api/loans/checkout")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(inputDto)))
                .andExpect(status().isCreated());
    }

    @Test
    @WithMockUser(username = "1", authorities = "USER")
    void testCheckoutBook_Success_AsRegularUser() throws Exception {
        // Regular users can checkout books (to themselves)
        LoanDto inputDto = new LoanDto();
        inputDto.setBookId(1L);
        inputDto.setUserId(1L);  // Their own user ID
        LoanDto returnedDto = new LoanDto();
        returnedDto.setId(1L);
        returnedDto.setBookId(1L);
        returnedDto.setUserId(1L);
        when(loanService.checkoutBook(any(LoanDto.class))).thenReturn(returnedDto);

        mockMvc.perform(post("/api/loans/checkout")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(inputDto)))
                .andExpect(status().isCreated());
    }

    @Test
    void testCheckoutBook_Unauthorized() throws Exception {
        // No authentication
        LoanDto inputDto = new LoanDto();
        inputDto.setBookId(1L);
        inputDto.setUserId(1L);

        mockMvc.perform(post("/api/loans/checkout")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(inputDto)))
                .andExpect(status().isUnauthorized());
    }

    // ==================== GET /api/loans Tests ====================

    @Test
    @WithMockUser(authorities = "LIBRARIAN")
    void testGetAllLoans_Success_AsLibrarian() throws Exception {
        // Librarians see all loans
        LoanDto dto = new LoanDto();
        dto.setId(1L);
        dto.setBookId(1L);
        when(loanService.getAllLoans(false)).thenReturn(Collections.singletonList(dto));

        mockMvc.perform(get("/api/loans"))
                .andExpect(status().isOk());

        when(loanService.getAllLoans(true)).thenReturn(Collections.singletonList(dto));

        mockMvc.perform(get("/api/loans?showAll=true"))
                .andExpect(status().isOk());
    }

    @Test
    @WithMockUser(username = "1", authorities = "USER")
    void testGetAllLoans_Success_AsRegularUser() throws Exception {
        // Regular users see only their own loans
        LoanDto dto = new LoanDto();
        dto.setId(1L);
        dto.setBookId(1L);
        dto.setUserId(2L);
        when(loanService.getLoansByUserId(eq(1L), eq(false)))
                .thenReturn(Collections.singletonList(dto));

        mockMvc.perform(get("/api/loans"))
                .andExpect(status().isOk());
    }

    @Test
    @WithMockUser(username = "1", authorities = "USER")
    void testGetAllLoans_RegularUserSeesOnlyOwnLoans() throws Exception {
        // Verify regular user gets filtered results
        LoanDto ownLoan = new LoanDto();
        ownLoan.setId(1L);
        ownLoan.setBookId(1L);
        ownLoan.setUserId(2L);

        when(loanService.getLoansByUserId(eq(1L), eq(false)))
                .thenReturn(Collections.singletonList(ownLoan));

        mockMvc.perform(get("/api/loans"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].userId").value(2L));
    }

    @Test
    void testGetAllLoans_Unauthorized() throws Exception {
        // No authentication
        mockMvc.perform(get("/api/loans"))
                .andExpect(status().isUnauthorized());
    }

    // ==================== GET /api/loans/{id} Tests ====================

    @Test
    @WithMockUser(authorities = "LIBRARIAN")
    void testGetLoanById_Success_AsLibrarian() throws Exception {
        LoanDto loanDto = new LoanDto();
        loanDto.setId(1L);
        loanDto.setBookId(1L);
        when(loanService.getLoanById(1L)).thenReturn(loanDto);

        mockMvc.perform(get("/api/loans/1"))
                .andExpect(status().isOk());
    }

    @Test
    @WithMockUser(username = "1", authorities = "USER")
    void testGetLoanById_Forbidden_AsRegularUser() throws Exception {
        // Regular user (id=1) tries to view a loan belonging to a different user (id=2) → 403
        LoanDto otherUserLoan = new LoanDto();
        otherUserLoan.setId(1L);
        otherUserLoan.setUserId(2L); // owned by user 2, not the authenticated user 1
        when(loanService.getLoanById(1L)).thenReturn(otherUserLoan);

        mockMvc.perform(get("/api/loans/1"))
                .andExpect(status().isForbidden());
    }

    @Test
    void testGetLoanById_Unauthorized() throws Exception {
        mockMvc.perform(get("/api/loans/1"))
                .andExpect(status().isUnauthorized());
    }

    // ==================== PUT /api/loans/{id} Tests ====================

    @Test
    @WithMockUser(authorities = "LIBRARIAN")
    void testUpdateLoan_Success_AsLibrarian() throws Exception {
        LoanDto inputDto = new LoanDto();
        inputDto.setBookId(1L);
        inputDto.setUserId(1L);
        LoanDto returnedDto = new LoanDto();
        returnedDto.setId(1L);
        returnedDto.setBookId(1L);
        returnedDto.setUserId(1L);
        when(loanService.updateLoan(eq(1L), any(LoanDto.class))).thenReturn(returnedDto);

        mockMvc.perform(put("/api/loans/1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(inputDto)))
                .andExpect(status().isOk());
    }

    @Test
    @WithMockUser(username = "1", authorities = "USER")
    void testUpdateLoan_Forbidden_AsRegularUser() throws Exception {
        // Regular users cannot update loans
        LoanDto inputDto = new LoanDto();
        inputDto.setBookId(1L);
        inputDto.setUserId(1L);

        mockMvc.perform(put("/api/loans/1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(inputDto)))
                .andExpect(status().isForbidden());
    }

    @Test
    void testUpdateLoan_Unauthorized() throws Exception {
        LoanDto inputDto = new LoanDto();
        inputDto.setBookId(1L);
        inputDto.setUserId(1L);

        mockMvc.perform(put("/api/loans/1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(inputDto)))
                .andExpect(status().isUnauthorized());
    }

    // ==================== DELETE /api/loans/{id} Tests ====================

    @Test
    @WithMockUser(authorities = "LIBRARIAN")
    void testDeleteLoan_Success_AsLibrarian() throws Exception {
        doNothing().when(loanService).deleteLoan(1L);

        mockMvc.perform(delete("/api/loans/1"))
                .andExpect(status().isNoContent());
    }

    @Test
    @WithMockUser(username = "1", authorities = "USER")
    void testDeleteLoan_Forbidden_AsRegularUser() throws Exception {
        // Regular users cannot delete loans
        mockMvc.perform(delete("/api/loans/1"))
                .andExpect(status().isForbidden());
    }

    @Test
    void testDeleteLoan_Unauthorized() throws Exception {
        mockMvc.perform(delete("/api/loans/1"))
                .andExpect(status().isUnauthorized());
    }

    // ==================== PUT /api/loans/return/{id} Tests ====================

    @Test
    @WithMockUser(authorities = "LIBRARIAN")
    void testReturnBook_Success_AsLibrarian() throws Exception {
        LoanDto returnedDto = new LoanDto();
        returnedDto.setId(1L);
        when(loanService.returnBook(1L)).thenReturn(returnedDto);

        mockMvc.perform(put("/api/loans/return/1"))
                .andExpect(status().isOk());
    }

    @Test
    @WithMockUser(username = "1", authorities = "USER")
    void testReturnBook_Forbidden_AsRegularUser() throws Exception {
        // Regular users cannot return books (librarian-only)
        mockMvc.perform(put("/api/loans/return/1"))
                .andExpect(status().isForbidden());
    }

    @Test
    void testReturnBook_Unauthorized() throws Exception {
        mockMvc.perform(put("/api/loans/return/1"))
                .andExpect(status().isUnauthorized());
    }

    // ==================== Additional Tests for Coverage ====================

    @Test
    @WithMockUser(authorities = "LIBRARIAN")
    void testGetLoanById_NotFound() throws Exception {
        when(loanService.getLoanById(999L)).thenReturn(null);

        mockMvc.perform(get("/api/loans/999"))
                .andExpect(status().isNotFound());
    }

    @Test
    @WithMockUser(authorities = "LIBRARIAN")
    void testReturnBook_NotFound() throws Exception {
        when(loanService.returnBook(999L)).thenReturn(null);

        mockMvc.perform(put("/api/loans/return/999"))
                .andExpect(status().isNotFound());
    }

    @Test
    @WithMockUser(authorities = "LIBRARIAN")
    void testCheckoutBook_InvalidInput_MissingBookId() throws Exception {
        LoanDto inputDto = new LoanDto();
        inputDto.setUserId(1L);
        // bookId is null - should fail validation

        mockMvc.perform(post("/api/loans/checkout")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(inputDto)))
                .andExpect(status().isBadRequest());
    }

    @Test
    @WithMockUser(authorities = "LIBRARIAN")
    void testCheckoutBook_InvalidInput_MissingUserId() throws Exception {
        LoanDto inputDto = new LoanDto();
        inputDto.setBookId(1L);
        // userId is null - should fail validation

        mockMvc.perform(post("/api/loans/checkout")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(inputDto)))
                .andExpect(status().isBadRequest());
    }

    @Test
    @WithMockUser(username = "1", authorities = "USER")
    void testCheckoutBook_Forbidden_CheckoutToDifferentUser() throws Exception {
        // Regular user attempting to checkout a book to a different user
        LoanDto inputDto = new LoanDto();
        inputDto.setBookId(1L);
        inputDto.setUserId(999L);  // Different user ID

        mockMvc.perform(post("/api/loans/checkout")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(inputDto)))
                .andExpect(status().isForbidden());
    }

    // ==================== POST /api/loans/{id}/photo Tests ====================

    @Test
    @WithMockUser(authorities = "LIBRARIAN")
    void testAddLoanPhoto_Success_AsLibrarian() throws Exception {
        MockMultipartFile photo = new MockMultipartFile(
                "photo",
                "checkout-card.jpg",
                "image/jpeg",
                "test image content".getBytes()
        );
        LoanDto returnedDto = new LoanDto();
        returnedDto.setId(1L);
        returnedDto.setBookId(1L);
        returnedDto.setUserId(1L);
        returnedDto.setPhotoId(5L);
        when(loanService.addOrReplaceLoanPhoto(eq(1L), any(byte[].class), eq("image/jpeg")))
                .thenReturn(returnedDto);

        mockMvc.perform(multipart("/api/loans/1/photo").file(photo))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.photoId").value(5L));
    }

    @Test
    @WithMockUser(username = "1", authorities = "USER")
    void testAddLoanPhoto_Unauthorized_AsRegularUser() throws Exception {
        MockMultipartFile photo = new MockMultipartFile(
                "photo",
                "checkout-card.jpg",
                "image/jpeg",
                "test image content".getBytes()
        );

        mockMvc.perform(multipart("/api/loans/1/photo").file(photo))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(authorities = "LIBRARIAN")
    void testAddLoanPhoto_NotFound() throws Exception {
        MockMultipartFile photo = new MockMultipartFile(
                "photo",
                "checkout-card.jpg",
                "image/jpeg",
                "test image content".getBytes()
        );
        when(loanService.addOrReplaceLoanPhoto(eq(999L), any(byte[].class), eq("image/jpeg")))
                .thenReturn(null);

        mockMvc.perform(multipart("/api/loans/999/photo").file(photo))
                .andExpect(status().isNotFound());
    }

    // ==================== POST /api/loans/transcribe-checkout-card Tests ====================

    @Test
    @WithMockUser(authorities = "USER")
    void testTranscribeCheckoutCard_Success() throws Exception {
        // Arrange
        MockMultipartFile photo = new MockMultipartFile(
                "photo",
                "checkout-card.jpg",
                "image/jpeg",
                "test image content".getBytes()
        );

        CheckoutCardTranscriptionDto result = new CheckoutCardTranscriptionDto();
        result.setTitle("The Pushcart War");
        result.setAuthor("Jean Merrill");
        result.setCallNumber("PZ 7 .M5453 5");
        result.setLastDate("1-17-26");
        result.setLastIssuedTo("John");
        result.setLastDue("1-31-26");

        when(checkoutCardTranscriptionService.transcribeCheckoutCard(any(byte[].class), eq("image/jpeg")))
                .thenReturn(result);

        // Act & Assert - API returns camelCase JSON keys
        mockMvc.perform(multipart("/api/loans/transcribe-checkout-card")
                        .file(photo))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("The Pushcart War"))
                .andExpect(jsonPath("$.author").value("Jean Merrill"))
                .andExpect(jsonPath("$.callNumber").value("PZ 7 .M5453 5"))
                .andExpect(jsonPath("$.lastDate").value("1-17-26"))
                .andExpect(jsonPath("$.lastIssuedTo").value("John"))
                .andExpect(jsonPath("$.lastDue").value("1-31-26"));
    }

    @Test
    void testTranscribeCheckoutCard_Unauthorized() throws Exception {
        // No authentication
        MockMultipartFile photo = new MockMultipartFile(
                "photo",
                "checkout-card.jpg",
                "image/jpeg",
                "test image content".getBytes()
        );

        mockMvc.perform(multipart("/api/loans/transcribe-checkout-card")
                        .file(photo))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @WithMockUser(authorities = "USER")
    void testTranscribeCheckoutCard_EmptyFile() throws Exception {
        // Empty photo file
        MockMultipartFile photo = new MockMultipartFile(
                "photo",
                "checkout-card.jpg",
                "image/jpeg",
                new byte[0]
        );

        mockMvc.perform(multipart("/api/loans/transcribe-checkout-card")
                        .file(photo))
                .andExpect(status().isBadRequest());
    }

    @Test
    @WithMockUser(authorities = "USER")
    void testTranscribeCheckoutCard_NotAnImage() throws Exception {
        // Non-image file
        MockMultipartFile photo = new MockMultipartFile(
                "photo",
                "checkout-card.txt",
                "text/plain",
                "not an image".getBytes()
        );

        mockMvc.perform(multipart("/api/loans/transcribe-checkout-card")
                        .file(photo))
                .andExpect(status().isBadRequest());
    }
}
