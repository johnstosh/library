/*
 * (c) Copyright 2025 by Muczynski
 */
package com.muczynski.library.service;
import com.muczynski.library.exception.BookAlreadyLoanedException;
import com.muczynski.library.exception.LibraryException;

import com.muczynski.library.domain.Title;
import com.muczynski.library.domain.Loan;
import com.muczynski.library.domain.Photo;
import com.muczynski.library.domain.User;
import com.muczynski.library.email.EmailChangeKinds;
import com.muczynski.library.email.LoanMailSnapshot;
import com.muczynski.library.dto.LoanDto;
import com.muczynski.library.dto.PhotoDto;
import com.muczynski.library.dto.TitleLoanedDto;
import com.muczynski.library.exception.ResourceNotFoundException;
import com.muczynski.library.mapper.LoanMapper;
import com.muczynski.library.repository.BookRepository;
import com.muczynski.library.repository.LoanRepository;
import com.muczynski.library.repository.PhotoRepository;
import com.muczynski.library.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;
import java.util.stream.Collectors;

@Service
@Transactional
public class LoanService {

    private static final Logger logger = LoggerFactory.getLogger(LoanService.class);

    @Autowired
    private LoanRepository loanRepository;

    @Autowired
    private LoanMapper loanMapper;

    @Autowired
    private BookRepository bookRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PhotoRepository photoRepository;

    @Autowired
    private PhotoService photoService;

    @Autowired
    private EmailChangeQueue emailChangeQueue;

    /**
     * Whether this catalog title (this book record) currently has an open loan.
     * Does not reveal the borrower.
     */
    @Transactional(readOnly = true)
    public TitleLoanedDto getTitleLoaned(Long bookId) {
        Title book = bookRepository.findById(bookId)
                .orElseThrow(() -> new ResourceNotFoundException("Title", bookId));
        long activeLoans = loanRepository.countByBookIdAndReturnDateIsNull(bookId);
        return new TitleLoanedDto(book.getId(), book.getTitle(), activeLoans > 0);
    }

    public LoanDto checkoutBook(LoanDto loanDto) {
        Title book = bookRepository.findById(loanDto.getBookId()).orElseThrow(() -> new LibraryException("Title not found: " + loanDto.getBookId()));
        User user = userRepository.findById(loanDto.getUserId()).orElseThrow(() -> new LibraryException("User not found: " + loanDto.getUserId()));

        // Check if book is already on loan (has an active loan with no return date)
        long activeLoans = loanRepository.countByBookIdAndReturnDateIsNull(book.getId());
        if (activeLoans > 0) {
            throw new BookAlreadyLoanedException(book.getId());
        }

        LocalDate loanDate = loanDto.getLoanDate() != null ? loanDto.getLoanDate() : LocalDate.now();

        // Check for duplicate loan (same book, user, and date)
        List<Loan> existingLoans = loanRepository.findAllByBookIdAndUserIdAndLoanDateOrderByIdAsc(
                book.getId(), user.getId(), loanDate);
        if (!existingLoans.isEmpty()) {
            throw new LibraryException("A loan already exists for title '" + book.getTitle()
                    + "' and user '" + user.getUsername() + "' on " + loanDate);
        }

        Loan loan = new Loan();
        loan.setBook(book);
        loan.setUser(user);
        loan.setLoanDate(loanDate);
        loan.setDueDate(loanDto.getDueDate() != null ? loanDto.getDueDate() : loan.getLoanDate().plusWeeks(2));
        loan.setReturnDate(loanDto.getReturnDate());
        Loan savedLoan = loanRepository.save(loan);
        stageLoan(null, savedLoan);
        return loanMapper.toDto(savedLoan);
    }

    /**
     * Find or create a loan by book, user, and date.
     * @param bookId Book ID
     * @param userId User ID
     * @param loanDate Loan date
     * @return The existing or newly created loan
     */
    public Loan findOrCreateLoan(Long bookId, Long userId, LocalDate loanDate) {
        List<Loan> existing = loanRepository.findAllByBookIdAndUserIdAndLoanDateOrderByIdAsc(bookId, userId, loanDate);
        if (!existing.isEmpty()) {
            return existing.get(0);
        }
        Title book = bookRepository.findById(bookId).orElseThrow(() -> new LibraryException("Title not found: " + bookId));
        User user = userRepository.findById(userId).orElseThrow(() -> new LibraryException("User not found: " + userId));
        Loan loan = new Loan();
        loan.setBook(book);
        loan.setUser(user);
        loan.setLoanDate(loanDate);
        loan.setDueDate(loanDate.plusWeeks(2));
        return loanRepository.save(loan);
    }

    /**
     * Checkout a book with an associated checkout card photo.
     * The photo is stored and linked to the loan.
     *
     * @param loanDto The loan data
     * @param imageBytes The checkout card photo bytes
     * @param contentType The image content type (e.g., "image/jpeg")
     * @return The created loan DTO with photo information
     */
    public LoanDto checkoutBookWithPhoto(LoanDto loanDto, byte[] imageBytes, String contentType) {
        Title book = bookRepository.findById(loanDto.getBookId()).orElseThrow(() -> new LibraryException("Title not found: " + loanDto.getBookId()));
        User user = userRepository.findById(loanDto.getUserId()).orElseThrow(() -> new LibraryException("User not found: " + loanDto.getUserId()));

        // Check if book is already on loan (has an active loan with no return date)
        long activeLoans = loanRepository.countByBookIdAndReturnDateIsNull(book.getId());
        if (activeLoans > 0) {
            throw new BookAlreadyLoanedException(book.getId());
        }

        LocalDate loanDate = loanDto.getLoanDate() != null ? loanDto.getLoanDate() : LocalDate.now();

        // Check for duplicate loan (same book, user, and date)
        List<Loan> existingLoans = loanRepository.findAllByBookIdAndUserIdAndLoanDateOrderByIdAsc(
                book.getId(), user.getId(), loanDate);
        if (!existingLoans.isEmpty()) {
            throw new LibraryException("A loan already exists for title '" + book.getTitle()
                    + "' and user '" + user.getUsername() + "' on " + loanDate);
        }

        // Create the loan
        Loan loan = new Loan();
        loan.setBook(book);
        loan.setUser(user);
        loan.setLoanDate(loanDate);
        loan.setDueDate(loanDto.getDueDate() != null ? loanDto.getDueDate() : loan.getLoanDate().plusWeeks(2));
        loan.setReturnDate(loanDto.getReturnDate());
        Loan savedLoan = loanRepository.save(loan);

        // Create and associate the checkout card photo
        if (imageBytes != null && imageBytes.length > 0) {
            // Correct orientation and resize to prevent OOM errors when serving large phone photos
            byte[] processedBytes = photoService.processLoanPhoto(imageBytes, contentType);
            Photo photo = new Photo();
            photo.setLoan(savedLoan);
            photo.setImage(processedBytes);
            photo.setContentType("image/jpeg");
            photo.setCaption("Checkout card photo");
            photo.setPhotoOrder(0);
            photo.setImageChecksum(computeChecksum(processedBytes));
            photoRepository.save(photo);
            logger.info("Created checkout card photo for loan ID {} with checksum {}", savedLoan.getId(), photo.getImageChecksum());
        }

        stageLoan(null, savedLoan);
        return loanMapper.toDto(savedLoan);
    }

    /**
     * Compute SHA-256 checksum of image bytes
     */
    private String computeChecksum(byte[] imageBytes) {
        if (imageBytes == null || imageBytes.length == 0) {
            return null;
        }
        try {
            java.security.MessageDigest digest = java.security.MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(imageBytes);
            StringBuilder hexString = new StringBuilder();
            for (byte b : hash) {
                String hex = Integer.toHexString(0xff & b);
                if (hex.length() == 1) {
                    hexString.append('0');
                }
                hexString.append(hex);
            }
            return hexString.toString();
        } catch (java.security.NoSuchAlgorithmException e) {
            logger.error("SHA-256 algorithm not available", e);
            return null;
        }
    }

    public LoanDto returnBook(Long loanId) {
        Loan loan = loanRepository.findById(loanId).orElse(null);
        if (loan != null) {
            LoanMailSnapshot before = LoanMailSnapshot.from(loan);
            loan.setReturnDate(LocalDate.now());
            Loan savedLoan = loanRepository.save(loan);
            stageLoan(before, savedLoan);
            return loanMapper.toDto(savedLoan);
        }
        return null;
    }

    public List<LoanDto> getAllLoans(boolean showAll) {
        logger.info("LoanService.getAllLoans called with showAll={}", showAll);
        List<Loan> loans;
        if (showAll) {
            loans = loanRepository.findAllByOrderByDueDateAsc();
            logger.info("LoanService.getAllLoans: Found {} total loans (showAll=true)", loans.size());
        } else {
            loans = loanRepository.findAllByReturnDateIsNullOrderByDueDateAsc();
            logger.info("LoanService.getAllLoans: Found {} active loans (showAll=false)", loans.size());
        }
        if (!loans.isEmpty()) {
            logger.debug("LoanService.getAllLoans: First loan - id={}, bookId={}, userId={}, returnDate={}",
                loans.get(0).getId(),
                loans.get(0).getBook() != null ? loans.get(0).getBook().getId() : null,
                loans.get(0).getUser() != null ? loans.get(0).getUser().getId() : null,
                loans.get(0).getReturnDate());
        }
        List<LoanDto> result = loans.stream()
                .map(loanMapper::toDto)
                .collect(Collectors.toList());
        logger.info("LoanService.getAllLoans: Returning {} loan DTOs", result.size());
        return result;
    }

    public List<LoanDto> getLoansByUserId(Long userId, boolean showAll) {
        logger.info("LoanService.getLoansByUserId called with userId={}, showAll={}", userId, showAll);
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new LibraryException("User not found: " + userId));
        logger.info("LoanService.getLoansByUserId: Found user with id={}, username={}", user.getId(), user.getUsername());

        // Debug: Compare count method (which works) vs fetch method
        long countByUserId = loanRepository.countByUserIdAndReturnDateIsNull(userId);
        logger.info("LoanService.getLoansByUserId: countByUserIdAndReturnDateIsNull({})={}", userId, countByUserId);

        List<Loan> loans;
        if (showAll) {
            // Use the new userId-based query method
            loans = loanRepository.findAllByUserIdOrderByDueDateAsc(userId);
            logger.info("LoanService.getLoansByUserId: findAllByUserIdOrderByDueDateAsc returned {} loans", loans.size());

            // Debug comparison with User entity method
            List<Loan> loansViaUserEntity = loanRepository.findAllByUserOrderByDueDateAsc(user);
            logger.info("LoanService.getLoansByUserId: [DEBUG] findAllByUserOrderByDueDateAsc (User entity) returned {} loans", loansViaUserEntity.size());
        } else {
            // Use the new userId-based query method
            loans = loanRepository.findAllByUserIdAndReturnDateIsNullOrderByDueDateAsc(userId);
            logger.info("LoanService.getLoansByUserId: findAllByUserIdAndReturnDateIsNullOrderByDueDateAsc returned {} loans", loans.size());

            // Debug comparison with User entity method
            List<Loan> loansViaUserEntity = loanRepository.findAllByUserAndReturnDateIsNullOrderByDueDateAsc(user);
            logger.info("LoanService.getLoansByUserId: [DEBUG] findAllByUserAndReturnDateIsNullOrderByDueDateAsc (User entity) returned {} loans", loansViaUserEntity.size());
        }

        if (!loans.isEmpty()) {
            Loan firstLoan = loans.get(0);
            logger.info("LoanService.getLoansByUserId: First loan - id={}, bookId={}, userId={}, loanDate={}, returnDate={}",
                firstLoan.getId(),
                firstLoan.getBook() != null ? firstLoan.getBook().getId() : null,
                firstLoan.getUser() != null ? firstLoan.getUser().getId() : null,
                firstLoan.getLoanDate(),
                firstLoan.getReturnDate());
        }

        List<LoanDto> result = loans.stream()
                .map(loanMapper::toDto)
                .collect(Collectors.toList());
        logger.info("LoanService.getLoansByUserId: Returning {} loan DTOs", result.size());
        return result;
    }

    public LoanDto getLoanById(Long id) {
        return loanRepository.findById(id)
                .map(loanMapper::toDto)
                .orElse(null);
    }

    public LoanDto updateLoan(Long id, LoanDto loanDto) {
        Loan loan = loanRepository.findById(id).orElseThrow(() -> new LibraryException("Loan not found: " + id));
        LoanMailSnapshot before = LoanMailSnapshot.from(loan);
        if (loanDto.getLoanDate() != null) {
            loan.setLoanDate(loanDto.getLoanDate());
        }
        if (loanDto.getDueDate() != null) {
            loan.setDueDate(loanDto.getDueDate());
        }
        if (loanDto.getReturnDate() != null) {
            loan.setReturnDate(loanDto.getReturnDate());
        }
        if (loanDto.getBookId() != null) {
            loan.setBook(bookRepository.findById(loanDto.getBookId()).orElseThrow(() -> new LibraryException("Title not found: " + loanDto.getBookId())));
        }
        if (loanDto.getUserId() != null) {
            loan.setUser(userRepository.findById(loanDto.getUserId()).orElseThrow(() -> new LibraryException("User not found: " + loanDto.getUserId())));
        }
        Loan savedLoan = loanRepository.save(loan);
        stageLoan(before, savedLoan);
        return loanMapper.toDto(savedLoan);
    }

    /**
     * Add or replace the checkout card photo for a loan.
     * If a photo already exists, it is deleted before the new one is added.
     *
     * @param loanId      The loan ID
     * @param imageBytes  The image bytes
     * @param contentType The image content type (e.g., "image/jpeg")
     * @return Updated LoanDto, or null if loan not found
     */
    public LoanDto addOrReplaceLoanPhoto(Long loanId, byte[] imageBytes, String contentType) {
        Loan loan = loanRepository.findById(loanId).orElse(null);
        if (loan == null) {
            return null;
        }
        // Delete existing photo if present
        photoRepository.findByLoanId(loanId).ifPresent(existingPhoto -> {
            logger.info("Replacing existing checkout card photo {} for loan {}", existingPhoto.getId(), loanId);
            photoRepository.delete(existingPhoto);
        });
        // Create new photo — correct orientation and resize to prevent OOM when serving large phone photos
        byte[] processedBytes = photoService.processLoanPhoto(imageBytes, contentType);
        Photo photo = new Photo();
        photo.setLoan(loan);
        photo.setImage(processedBytes);
        photo.setContentType("image/jpeg");
        photo.setCaption("Checkout card photo");
        photo.setPhotoOrder(0);
        photo.setImageChecksum(computeChecksum(processedBytes));
        photoRepository.save(photo);
        logger.info("Added/replaced checkout card photo for loan ID {} with checksum {}", loanId, photo.getImageChecksum());
        return loanMapper.toDto(loan);
    }

    public void deleteLoan(Long id) {
        Loan loan = loanRepository.findById(id)
                .orElseThrow(() -> new LibraryException("Loan not found: " + id));
        LoanMailSnapshot before = LoanMailSnapshot.from(loan);
        // Delete any associated checkout card photos first to avoid FK constraint violation
        photoRepository.findByLoanId(id).ifPresent(photo -> {
            logger.info("Deleting checkout card photo {} for loan {}", photo.getId(), id);
            photoRepository.delete(photo);
        });
        loanRepository.delete(loan);
        stageLoan(before, null);
    }

    private void stageLoan(LoanMailSnapshot before, Loan after) {
        try {
            if (emailChangeQueue == null) {
                return;
            }
            Long id = after != null ? after.getId() : before != null ? before.id() : null;
            if (id == null) {
                return;
            }
            emailChangeQueue.stage(
                    "loan:" + id,
                    EmailChangeKinds.LOAN,
                    before,
                    after == null ? null : LoanMailSnapshot.from(after));
        } catch (RuntimeException e) {
            logger.warn("Failed to queue loan email: {}", e.getMessage());
        }
    }
}
