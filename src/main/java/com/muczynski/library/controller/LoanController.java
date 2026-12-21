/*
 * (c) Copyright 2025 by Muczynski
 */
package com.muczynski.library.controller;

import com.muczynski.library.dto.CheckoutCardTranscriptionDto;
import com.muczynski.library.dto.LoanDto;
import com.muczynski.library.dto.TitleLoanedDto;
import com.muczynski.library.exception.InsufficientPermissionsException;
import com.muczynski.library.exception.GrokCreditsExhaustedException;
import com.muczynski.library.exception.LibraryException;
import com.muczynski.library.service.CheckoutCardTranscriptionService;
import com.muczynski.library.service.LoanService;
import com.muczynski.library.service.UserService;
import com.muczynski.library.util.SecurityUtils;
import jakarta.validation.Valid;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.List;

@RestController
@RequestMapping("/api/loans")
public class LoanController {

    private static final Logger logger = LoggerFactory.getLogger(LoanController.class);

    @Autowired
    private LoanService loanService;

    @Autowired
    private UserService userService;

    @Autowired
    private CheckoutCardTranscriptionService checkoutCardTranscriptionService;

    /**
     * Public catalog availability: whether this book title is currently on loan.
     * Does not include borrower identity.
     */
    @GetMapping("/title-loaned")
    @PreAuthorize("permitAll()")
    public ResponseEntity<TitleLoanedDto> getTitleLoaned(@RequestParam Long bookId) {
        return ResponseEntity.ok(loanService.getTitleLoaned(bookId));
    }

    @PostMapping("/checkout")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<?> checkoutBook(@Valid @RequestBody LoanDto loanDto, Authentication authentication) {
        // Regular users can only checkout books to themselves
        boolean isLibrarian = SecurityUtils.isLibrarian(authentication);
        if (!isLibrarian) {
            // For non-librarians, verify they're checking out to themselves
            // The principal name is the database user ID (not username)
            Long authenticatedUserId = Long.parseLong(authentication.getName());
            logger.debug("Regular user ID {} attempting to checkout book", authenticatedUserId);
            if (!authenticatedUserId.equals(loanDto.getUserId())) {
                logger.warn("User ID {} attempted to checkout book to different user ID {}", authenticatedUserId, loanDto.getUserId());
                throw new InsufficientPermissionsException("You can only checkout titles to yourself");
            }
        }
        LoanDto created = loanService.checkoutBook(loanDto);
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @PutMapping("/return/{id}")
    @PreAuthorize("hasAuthority('LIBRARIAN')")
    public ResponseEntity<?> returnBook(@PathVariable Long id) {
        try {
            LoanDto updated = loanService.returnBook(id);
            return updated != null ? ResponseEntity.ok(updated) : ResponseEntity.notFound().build();
        } catch (Exception e) {
            logger.warn("Failed to return loan ID {}: {}", id, e.getMessage(), e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(e.getMessage());
        }
    }

    @GetMapping
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<?> getAllLoans(@RequestParam(defaultValue = "false") boolean showAll, Authentication authentication) {
        logger.info("LoanController.getAllLoans: showAll={}, principal={}, principalClass={}",
            showAll, authentication.getName(), authentication.getPrincipal().getClass().getSimpleName());
        logger.info("LoanController.getAllLoans: authorities={}", authentication.getAuthorities());
        try {
            // Librarians see all loans, regular users see only their own loans
            boolean isLibrarian = SecurityUtils.isLibrarian(authentication);
            logger.info("LoanController.getAllLoans: isLibrarian={}", isLibrarian);
            List<LoanDto> loans;
            if (isLibrarian) {
                loans = loanService.getAllLoans(showAll);
                logger.info("LoanController.getAllLoans: Librarian retrieved {} loans", loans.size());
            } else {
                // The principal name is the database user ID (not username) for OAuth users
                // For form login users, we need to look up the user by username
                String principalName = authentication.getName();
                Long userId;
                try {
                    userId = Long.parseLong(principalName);
                    logger.info("LoanController.getAllLoans: Parsed principal as user ID: {}", userId);
                } catch (NumberFormatException e) {
                    // Principal is a username (form login), look up user ID
                    logger.info("LoanController.getAllLoans: Principal '{}' is not a number, treating as username", principalName);
                    userId = userService.getUserIdByUsernameOrSsoSubject(principalName);
                    logger.info("LoanController.getAllLoans: Looked up user ID {} for username '{}'", userId, principalName);
                    if (userId == null) {
                        throw new LibraryException("User not found: " + principalName);
                    }
                }
                loans = loanService.getLoansByUserId(userId, showAll);
                logger.info("LoanController.getAllLoans: User {} retrieved {} loans", userId, loans.size());
            }
            logger.info("LoanController.getAllLoans: Returning {} loans to client", loans.size());
            return ResponseEntity.ok(loans);
        } catch (Exception e) {
            logger.warn("Failed to retrieve loans (showAll: {}): {}", showAll, e.getMessage(), e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(e.getMessage());
        }
    }

    @GetMapping("/{id}")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<?> getLoanById(@PathVariable Long id, Authentication authentication) {
        try {
            LoanDto loan = loanService.getLoanById(id);
            if (loan == null) {
                return ResponseEntity.notFound().build();
            }
            // Non-librarians can only view their own loans
            boolean isLibrarian = SecurityUtils.isLibrarian(authentication);
            if (!isLibrarian) {
                // Principal name is always the database user ID (set during login)
                Long currentUserId = Long.parseLong(authentication.getName());
                if (!loan.getUserId().equals(currentUserId)) {
                    return ResponseEntity.status(HttpStatus.FORBIDDEN).body("Access denied");
                }
            }
            return ResponseEntity.ok(loan);
        } catch (Exception e) {
            logger.warn("Failed to retrieve loan by ID {}: {}", id, e.getMessage(), e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(e.getMessage());
        }
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('LIBRARIAN')")
    public ResponseEntity<?> updateLoan(@PathVariable Long id, @Valid @RequestBody LoanDto loanDto) {
        try {
            LoanDto updated = loanService.updateLoan(id, loanDto);
            return ResponseEntity.ok(updated);
        } catch (Exception e) {
            logger.warn("Failed to update loan ID {} with DTO {}: {}", id, loanDto, e.getMessage(), e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(e.getMessage());
        }
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAuthority('LIBRARIAN')")
    public ResponseEntity<?> deleteLoan(@PathVariable Long id) {
        try {
            loanService.deleteLoan(id);
            return ResponseEntity.noContent().build();
        } catch (Exception e) {
            logger.warn("Failed to delete loan ID {}: {}", id, e.getMessage(), e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(e.getMessage());
        }
    }

    /**
     * Checkout a book with an optional checkout card photo.
     * Uses multipart form data to accept both loan data and photo.
     */
    @PostMapping(value = "/checkout-with-photo", consumes = "multipart/form-data")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<?> checkoutBookWithPhoto(
            @RequestParam("bookId") Long bookId,
            @RequestParam("userId") Long userId,
            @RequestParam(value = "loanDate", required = false) String loanDateStr,
            @RequestParam(value = "dueDate", required = false) String dueDateStr,
            @RequestParam(value = "photo", required = false) MultipartFile photo,
            Authentication authentication) {
        try {
            // Regular users can only checkout books to themselves
            boolean isLibrarian = SecurityUtils.isLibrarian(authentication);
            if (!isLibrarian) {
                Long authenticatedUserId = Long.parseLong(authentication.getName());
                if (!authenticatedUserId.equals(userId)) {
                    throw new InsufficientPermissionsException("You can only checkout titles to yourself");
                }
            }

            LoanDto loanDto = new LoanDto();
            loanDto.setBookId(bookId);
            loanDto.setUserId(userId);

            // Parse dates if provided
            if (loanDateStr != null && !loanDateStr.isEmpty()) {
                loanDto.setLoanDate(java.time.LocalDate.parse(loanDateStr));
            }
            if (dueDateStr != null && !dueDateStr.isEmpty()) {
                loanDto.setDueDate(java.time.LocalDate.parse(dueDateStr));
            }

            LoanDto created;
            if (photo != null && !photo.isEmpty()) {
                byte[] imageBytes = photo.getBytes();
                String contentType = photo.getContentType();
                if (contentType == null || !contentType.startsWith("image/")) {
                    return ResponseEntity.badRequest().body("File must be an image");
                }
                created = loanService.checkoutBookWithPhoto(loanDto, imageBytes, contentType);
            } else {
                created = loanService.checkoutBook(loanDto);
            }

            return ResponseEntity.status(HttpStatus.CREATED).body(created);
        } catch (IOException e) {
            logger.error("Failed to read photo file: {}", e.getMessage(), e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body("Failed to read photo file: " + e.getMessage());
        } catch (Exception e) {
            logger.error("Failed to checkout book with photo: {}", e.getMessage(), e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body("Failed to checkout: " + e.getMessage());
        }
    }

    /**
     * Add or replace the checkout card photo for an existing loan.
     */
    @PostMapping(value = "/{id}/photo", consumes = "multipart/form-data")
    @PreAuthorize("hasAuthority('LIBRARIAN')")
    public ResponseEntity<?> addLoanPhoto(@PathVariable Long id, @RequestParam("photo") MultipartFile photo) {
        try {
            if (photo.isEmpty()) {
                return ResponseEntity.badRequest().body("Photo file is empty");
            }
            byte[] imageBytes = photo.getBytes();
            String contentType = photo.getContentType();
            if (contentType == null || !contentType.startsWith("image/")) {
                return ResponseEntity.badRequest().body("File must be an image");
            }
            LoanDto updated = loanService.addOrReplaceLoanPhoto(id, imageBytes, contentType);
            return updated != null ? ResponseEntity.ok(updated) : ResponseEntity.notFound().build();
        } catch (IOException e) {
            logger.error("Failed to read photo file for loan ID {}: {}", id, e.getMessage(), e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body("Failed to read photo file: " + e.getMessage());
        } catch (Exception e) {
            logger.error("Failed to add loan photo for loan ID {}: {}", id, e.getMessage(), e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body("Failed to add photo: " + e.getMessage());
        }
    }

    @PostMapping("/transcribe-checkout-card")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<?> transcribeCheckoutCard(@RequestParam("photo") MultipartFile photo) {
        try {
            logger.info("Received checkout card photo for transcription: {} ({} bytes)",
                    photo.getOriginalFilename(), photo.getSize());

            if (photo.isEmpty()) {
                return ResponseEntity.badRequest().body("Photo file is empty");
            }

            byte[] imageBytes = photo.getBytes();
            String contentType = photo.getContentType();

            if (contentType == null || !contentType.startsWith("image/")) {
                return ResponseEntity.badRequest().body("File must be an image");
            }

            CheckoutCardTranscriptionDto result = checkoutCardTranscriptionService
                    .transcribeCheckoutCard(imageBytes, contentType);

            return ResponseEntity.ok(result);
        } catch (IOException e) {
            logger.error("Failed to read photo file: {}", e.getMessage(), e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body("Failed to read photo file: " + e.getMessage());
        } catch (LibraryException e) {
            logger.error("Transcription failed: {}", e.getMessage(), e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body("Transcription failed: " + e.getMessage());
        } catch (GrokCreditsExhaustedException e) {
            throw e;
        } catch (Exception e) {
            logger.error("Unexpected error during transcription: {}", e.getMessage(), e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body("Unexpected error: " + e.getMessage());
        }
    }
}
