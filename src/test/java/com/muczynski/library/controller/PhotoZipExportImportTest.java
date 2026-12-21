/*
 * (c) Copyright 2025 by Muczynski
 */
package com.muczynski.library.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.muczynski.library.domain.Author;
import com.muczynski.library.domain.Authority;
import com.muczynski.library.domain.Title;
import com.muczynski.library.domain.Loan;
import com.muczynski.library.domain.Photo;
import com.muczynski.library.domain.User;
import com.muczynski.library.dto.ChunkUploadResultDto;
import com.muczynski.library.dto.PhotoZipImportResultDto;
import com.muczynski.library.repository.AuthorRepository;
import com.muczynski.library.repository.AuthorityRepository;
import com.muczynski.library.repository.BookRepository;
import com.muczynski.library.repository.LoanRepository;
import com.muczynski.library.repository.PhotoRepository;
import com.muczynski.library.repository.UserRepository;
import com.muczynski.library.service.GooglePhotosService;
import com.muczynski.library.photostorage.client.GooglePhotosLibraryClient;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.support.TransactionTemplate;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.Set;
import java.util.UUID;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * Integration tests for photo ZIP export and chunked import functionality.
 * Tests the round-trip capability of exporting photos to ZIP and importing them back
 * via the chunked upload endpoint.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class PhotoZipExportImportTest {

    private static final int CHUNK_SIZE = 64 * 1024; // 64KB chunks for tests

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private PhotoRepository photoRepository;

    @Autowired
    private TransactionTemplate transactionTemplate;

    @Autowired
    private BookRepository bookRepository;

    @Autowired
    private AuthorRepository authorRepository;

    @Autowired
    private LoanRepository loanRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private AuthorityRepository authorityRepository;

    // Mock external Google Photos services
    @MockitoBean
    private GooglePhotosService googlePhotosService;

    @MockitoBean
    private GooglePhotosLibraryClient googlePhotosLibraryClient;

    private Title testBook;
    private Title testBook2;
    private Author testAuthor;
    private User testUser;
    private Loan testLoan;

    @BeforeEach
    void setUp() {
        // Clean up from previous tests (non-transactional tests don't roll back)
        // Photos must be deleted before loans (FK constraint on photo.loan_id)
        photoRepository.deleteAll();
        loanRepository.deleteAll();
        bookRepository.deleteAll();
        authorRepository.deleteAll();
        userRepository.deleteAll();

        // Find or create test authority (respect unique constraints)
        Authority librarianAuth = com.muczynski.library.TestEntityHelper.findOrCreateAuthority(authorityRepository, "LIBRARIAN");

        // Create test user
        testUser = new User();
        testUser.setUsername("testuser");
        testUser.setPassword("{bcrypt}$2a$10$...");
        testUser.setAuthorities(Set.of(librarianAuth));
        testUser = userRepository.save(testUser);

        // Create test author
        testAuthor = new Author();
        testAuthor.setName("Mark Twain");
        testAuthor = authorRepository.save(testAuthor);

        // Create test books
        testBook = new Title();
        testBook.setTitle("The Adventures of Tom Sawyer");
        testBook.setAuthor(testAuthor);
        testBook = bookRepository.save(testBook);

        testBook2 = new Title();
        testBook2.setTitle("Adventures of Huckleberry Finn");
        testBook2.setAuthor(testAuthor);
        testBook2 = bookRepository.save(testBook2);

        // Create test loan: testUser checks out testBook
        testLoan = new Loan();
        testLoan.setBook(testBook);
        testLoan.setUser(testUser);
        testLoan = loanRepository.save(testLoan);
    }

    @AfterEach
    void tearDown() {
        // Photos must be deleted before loans (FK constraint on photo.loan_id)
        photoRepository.deleteAll();
        loanRepository.deleteAll();
        bookRepository.deleteAll();
        authorRepository.deleteAll();
        userRepository.deleteAll();
    }

    private byte[] createDummyImage(int width, int height) throws Exception {
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        // Add some variation to make different images
        for (int x = 0; x < width; x++) {
            for (int y = 0; y < height; y++) {
                image.setRGB(x, y, (x * y) % 0xFFFFFF);
            }
        }
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        ImageIO.write(image, "jpg", baos);
        return baos.toByteArray();
    }

    private String computeChecksum(byte[] imageBytes) throws Exception {
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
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
    }

    private Photo createBookPhoto(Title book, String caption, int order) throws Exception {
        byte[] imageBytes = createDummyImage(200 + order, 300 + order);
        Photo photo = new Photo();
        photo.setBook(book);
        photo.setImage(imageBytes);
        photo.setContentType(MediaType.IMAGE_JPEG_VALUE);
        photo.setCaption(caption);
        photo.setPhotoOrder(order);
        photo.setImageChecksum(computeChecksum(imageBytes));
        photo.setExportStatus(Photo.ExportStatus.PENDING);
        return photoRepository.save(photo);
    }

    private Photo createAuthorPhoto(Author author, String caption) throws Exception {
        byte[] imageBytes = createDummyImage(250, 350);
        Photo photo = new Photo();
        photo.setAuthor(author);
        photo.setImage(imageBytes);
        photo.setContentType(MediaType.IMAGE_JPEG_VALUE);
        photo.setCaption(caption);
        photo.setPhotoOrder(0);
        photo.setImageChecksum(computeChecksum(imageBytes));
        photo.setExportStatus(Photo.ExportStatus.PENDING);
        return photoRepository.save(photo);
    }

    private Photo createLoanPhoto(Loan loan, String caption) throws Exception {
        byte[] imageBytes = createDummyImage(300, 200);
        Photo photo = new Photo();
        photo.setLoan(loan);
        photo.setImage(imageBytes);
        photo.setContentType(MediaType.IMAGE_JPEG_VALUE);
        photo.setCaption(caption);
        photo.setPhotoOrder(0);
        photo.setImageChecksum(computeChecksum(imageBytes));
        photo.setExportStatus(Photo.ExportStatus.PENDING);
        return photoRepository.save(photo);
    }

    /**
     * Build a ZIP file in memory from entries.
     */
    private byte[] buildZip(ZipEntryData... entries) throws Exception {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        try (ZipOutputStream zos = new ZipOutputStream(baos)) {
            for (ZipEntryData entry : entries) {
                zos.putNextEntry(new ZipEntry(entry.filename));
                zos.write(entry.data);
                zos.closeEntry();
            }
        }
        return baos.toByteArray();
    }

    private record ZipEntryData(String filename, byte[] data) {}

    /**
     * Send a ZIP byte array via the chunked upload endpoint, splitting into CHUNK_SIZE pieces.
     * Returns the final ChunkUploadResultDto (with complete=true and finalResult).
     */
    private ChunkUploadResultDto importZipChunked(byte[] zipBytes) throws Exception {
        return importZipChunked(zipBytes, CHUNK_SIZE);
    }

    private ChunkUploadResultDto importZipChunked(byte[] zipBytes, int chunkSize) throws Exception {
        String uploadId = UUID.randomUUID().toString();
        ChunkUploadResultDto lastResponse = null;
        int chunkIndex = 0;

        for (int offset = 0; offset < zipBytes.length; offset += chunkSize) {
            int end = Math.min(offset + chunkSize, zipBytes.length);
            byte[] chunk = Arrays.copyOfRange(zipBytes, offset, end);
            boolean isLast = end >= zipBytes.length;

            MvcResult result = mockMvc.perform(put("/api/photos/import-zip-chunk")
                            .header("X-Upload-Id", uploadId)
                            .header("X-Chunk-Index", chunkIndex)
                            .header("X-Is-Last-Chunk", isLast)
                            .contentType(MediaType.APPLICATION_OCTET_STREAM)
                            .content(chunk))
                    .andExpect(status().isOk())
                    .andReturn();

            lastResponse = objectMapper.readValue(
                    result.getResponse().getContentAsString(), ChunkUploadResultDto.class);
            chunkIndex++;
        }

        assertNotNull(lastResponse);
        assertTrue(lastResponse.isComplete(), "Final chunk response should be complete");
        assertNotNull(lastResponse.getFinalResult(), "Final chunk should have finalResult");
        return lastResponse;
    }

    // ===========================================
    // ZIP Export Tests
    // ===========================================

    @Test
    @WithMockUser(username = "1", authorities = "LIBRARIAN")
    void downloadPhotosAsZip_returnsZipFile() throws Exception {
        // Create photos
        createBookPhoto(testBook, "Tom Sawyer cover", 0);
        createAuthorPhoto(testAuthor, "Mark Twain portrait");

        MvcResult result = mockMvc.perform(get("/api/photo-export"))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", "application/zip"))
                .andExpect(header().string("Content-Disposition", containsString("attachment")))
                .andExpect(header().string("Content-Disposition", containsString("library-photos-")))
                .andReturn();

        byte[] zipBytes = result.getResponse().getContentAsByteArray();
        assertTrue(zipBytes.length > 0, "ZIP file should not be empty");

        // Verify ZIP contents
        int fileCount = 0;
        try (ZipInputStream zis = new ZipInputStream(new ByteArrayInputStream(zipBytes))) {
            ZipEntry entry;
            while ((entry = zis.getNextEntry()) != null) {
                fileCount++;
                String filename = entry.getName();
                assertTrue(
                    filename.startsWith("book-") || filename.startsWith("author-"),
                    "Filename should start with book- or author-: " + filename
                );
                assertTrue(
                    filename.endsWith(".jpg"),
                    "Filename should end with .jpg: " + filename
                );
            }
        }
        assertEquals(2, fileCount, "ZIP should contain 2 files");
    }

    @Test
    @WithMockUser(username = "1", authorities = "LIBRARIAN")
    void downloadPhotosAsZip_multiplePhotosPerBook_usesNumberSuffix() throws Exception {
        // Create multiple photos for same book
        createBookPhoto(testBook, "Cover", 0);
        createBookPhoto(testBook, "Back cover", 1);
        createBookPhoto(testBook, "Spine", 2);

        MvcResult result = mockMvc.perform(get("/api/photo-export"))
                .andExpect(status().isOk())
                .andReturn();

        byte[] zipBytes = result.getResponse().getContentAsByteArray();

        // Verify ZIP contains files with number suffixes
        boolean hasBaseName = false;
        boolean hasSuffix2 = false;
        boolean hasSuffix3 = false;

        try (ZipInputStream zis = new ZipInputStream(new ByteArrayInputStream(zipBytes))) {
            ZipEntry entry;
            while ((entry = zis.getNextEntry()) != null) {
                String filename = entry.getName();
                // New format preserves complete book name with spaces
                if (filename.equals("book-The Adventures of Tom Sawyer.jpg")) {
                    hasBaseName = true;
                } else if (filename.equals("book-The Adventures of Tom Sawyer-2.jpg")) {
                    hasSuffix2 = true;
                } else if (filename.equals("book-The Adventures of Tom Sawyer-3.jpg")) {
                    hasSuffix3 = true;
                }
            }
        }

        assertTrue(hasBaseName, "Should have base filename without suffix");
        assertTrue(hasSuffix2, "Should have filename with -2 suffix");
        assertTrue(hasSuffix3, "Should have filename with -3 suffix");
    }

    @Test
    @WithMockUser(username = "1", authorities = "LIBRARIAN")
    void downloadPhotosAsZip_noPhotos_returnsBadRequest() throws Exception {
        mockMvc.perform(get("/api/photo-export"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message", containsString("No photos")));
    }

    @Test
    @WithMockUser(username = "1")
    void downloadPhotosAsZip_requiresLibrarianAuthority() throws Exception {
        mockMvc.perform(get("/api/photo-export"))
                .andExpect(status().isForbidden());
    }

    @Test
    void downloadPhotosAsZip_requiresAuthentication() throws Exception {
        mockMvc.perform(get("/api/photo-export"))
                .andExpect(status().isUnauthorized());
    }

    // ===========================================
    // Chunked ZIP Import Tests
    // ===========================================

    @Test
    @WithMockUser(username = "1", authorities = "LIBRARIAN")
    void importFromZipChunked_importsBookPhotos() throws Exception {
        byte[] zipBytes = buildZip(
                new ZipEntryData("book-the-adventures-of-tom-sawyer.jpg", createDummyImage(100, 100))
        );

        ChunkUploadResultDto result = importZipChunked(zipBytes);
        PhotoZipImportResultDto finalResult = result.getFinalResult();

        assertEquals(1, finalResult.getTotalFiles());
        assertEquals(1, finalResult.getSuccessCount());
        assertEquals(0, finalResult.getFailureCount());
        assertEquals("SUCCESS", finalResult.getItems().get(0).getStatus());
        assertEquals("book", finalResult.getItems().get(0).getEntityType());
        assertEquals("The Adventures of Tom Sawyer", finalResult.getItems().get(0).getEntityName());

        // Verify photo was created (within transaction for OID LOB access)
        transactionTemplate.executeWithoutResult(status -> {
            var photos = photoRepository.findByBookIdOrderByPhotoOrder(testBook.getId());
            assertEquals(1, photos.size(), "Book should have 1 photo");
        });
    }

    @Test
    @WithMockUser(username = "1", authorities = "LIBRARIAN")
    void importFromZipChunked_importsAuthorPhotos() throws Exception {
        byte[] zipBytes = buildZip(
                new ZipEntryData("author-mark-twain.jpg", createDummyImage(100, 100))
        );

        ChunkUploadResultDto result = importZipChunked(zipBytes);
        PhotoZipImportResultDto finalResult = result.getFinalResult();

        assertEquals(1, finalResult.getSuccessCount());
        assertEquals("author", finalResult.getItems().get(0).getEntityType());
        assertEquals("Mark Twain", finalResult.getItems().get(0).getEntityName());

        // Verify photo was created (within transaction for OID LOB access)
        transactionTemplate.executeWithoutResult(status -> {
            var photos = photoRepository.findByAuthorId(testAuthor.getId());
            assertEquals(1, photos.size(), "Author should have 1 photo");
        });
    }

    @Test
    @WithMockUser(username = "1", authorities = "LIBRARIAN")
    void importFromZipChunked_importsLoanPhotos() throws Exception {
        // sanitizeForLoanFilename("The Adventures of Tom Sawyer") = "theadventuresoftomsawyer"
        // sanitizeForLoanFilename("testuser") = "testuser"
        byte[] zipBytes = buildZip(
                new ZipEntryData("loan-theadventuresoftomsawyer-testuser.jpg", createDummyImage(100, 100))
        );

        ChunkUploadResultDto result = importZipChunked(zipBytes);
        PhotoZipImportResultDto finalResult = result.getFinalResult();

        assertEquals(1, finalResult.getTotalFiles());
        assertEquals(1, finalResult.getSuccessCount());
        assertEquals(0, finalResult.getFailureCount());
        assertEquals("SUCCESS", finalResult.getItems().get(0).getStatus());
        assertEquals("loan", finalResult.getItems().get(0).getEntityType());

        // Verify photo was associated with the correct loan
        long loanPhotoCount = photoRepository.countByLoanId(testLoan.getId());
        assertEquals(1, loanPhotoCount, "Loan should have 1 photo after import");

        String storedChecksum = photoRepository.findFirstPhotoChecksumByLoanId(testLoan.getId());
        assertNotNull(storedChecksum, "Imported loan photo should have a checksum");
    }

    @Test
    @WithMockUser(username = "1", authorities = "LIBRARIAN")
    void importFromZipChunked_skipsUnrecognizedFilenames() throws Exception {
        byte[] imageBytes = createDummyImage(100, 100);
        byte[] zipBytes = buildZip(
                new ZipEntryData("book-the-adventures-of-tom-sawyer.jpg", imageBytes),
                new ZipEntryData("random-photo.jpg", imageBytes),
                new ZipEntryData("readme.txt", "Hello".getBytes())
        );

        ChunkUploadResultDto result = importZipChunked(zipBytes);
        PhotoZipImportResultDto finalResult = result.getFinalResult();

        assertEquals(3, finalResult.getTotalFiles());
        assertEquals(1, finalResult.getSuccessCount());
        assertEquals(2, finalResult.getSkippedCount());
    }

    @Test
    @WithMockUser(username = "1", authorities = "LIBRARIAN")
    void importFromZipChunked_failsForUnknownEntity() throws Exception {
        byte[] zipBytes = buildZip(
                new ZipEntryData("book-nonexistent-book-title.jpg", createDummyImage(100, 100))
        );

        ChunkUploadResultDto result = importZipChunked(zipBytes);
        PhotoZipImportResultDto finalResult = result.getFinalResult();

        assertEquals(1, finalResult.getFailureCount());
        assertEquals("FAILURE", finalResult.getItems().get(0).getStatus());
        assertTrue(finalResult.getItems().get(0).getErrorMessage().contains("No title found"));
    }

    @Test
    @WithMockUser(username = "1")
    void importFromZipChunked_requiresLibrarianAuthority() throws Exception {
        byte[] zipBytes = buildZip(
                new ZipEntryData("book-test.jpg", createDummyImage(100, 100))
        );

        mockMvc.perform(put("/api/photos/import-zip-chunk")
                        .header("X-Upload-Id", UUID.randomUUID().toString())
                        .header("X-Chunk-Index", 0)
                        .header("X-Is-Last-Chunk", true)
                        .contentType(MediaType.APPLICATION_OCTET_STREAM)
                        .content(zipBytes))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(username = "1", authorities = "LIBRARIAN")
    void importFromZipChunked_multipleChunks_processesCorrectly() throws Exception {
        byte[] imageBytes = createDummyImage(100, 100);
        byte[] zipBytes = buildZip(
                new ZipEntryData("book-the-adventures-of-tom-sawyer.jpg", imageBytes),
                new ZipEntryData("author-mark-twain.jpg", imageBytes)
        );

        // Use very small chunks to force multiple round-trips
        ChunkUploadResultDto result = importZipChunked(zipBytes, zipBytes.length / 5 + 1);
        PhotoZipImportResultDto finalResult = result.getFinalResult();

        assertEquals(2, finalResult.getTotalFiles());
        assertEquals(2, finalResult.getSuccessCount());
        assertEquals(0, finalResult.getFailureCount());
    }

    // ===========================================
    // Round-Trip Test: Export -> Chunked Import
    // ===========================================

    @Test
    @WithMockUser(username = "1", authorities = "LIBRARIAN")
    void exportThenChunkedImport_roundTrip_preservesPhotos() throws Exception {
        // Step 1: Create some photos
        createBookPhoto(testBook, "Cover", 0);
        createBookPhoto(testBook, "Back", 1);
        createAuthorPhoto(testAuthor, "Portrait");

        long originalPhotoCount = transactionTemplate.execute(status -> (long) photoRepository.findAll().size());
        assertEquals(3, originalPhotoCount);

        // Step 2: Export to ZIP
        MvcResult exportResult = mockMvc.perform(get("/api/photo-export"))
                .andExpect(status().isOk())
                .andReturn();

        byte[] exportedZipBytes = exportResult.getResponse().getContentAsByteArray();
        assertTrue(exportedZipBytes.length > 0);

        // Step 3: Delete all photos (simulate restore scenario)
        transactionTemplate.executeWithoutResult(status -> photoRepository.deleteAll());
        assertEquals(0L, (long) transactionTemplate.execute(status -> (long) photoRepository.findAll().size()));

        // Step 4: Import via chunked endpoint
        ChunkUploadResultDto result = importZipChunked(exportedZipBytes);
        PhotoZipImportResultDto finalResult = result.getFinalResult();

        assertEquals(3, finalResult.getSuccessCount());
        assertEquals(0, finalResult.getFailureCount());

        // Step 5: Verify photos were restored (within transaction for OID LOB access)
        transactionTemplate.executeWithoutResult(status -> {
            var restoredPhotos = photoRepository.findAll();
            assertEquals(3, restoredPhotos.size(), "All 3 photos should be restored");

            var bookPhotos = photoRepository.findByBookIdOrderByPhotoOrder(testBook.getId());
            assertEquals(2, bookPhotos.size(), "Book should have 2 photos");

            var authorPhotos = photoRepository.findByAuthorId(testAuthor.getId());
            assertEquals(1, authorPhotos.size(), "Author should have 1 photo");
        });
    }

    @Test
    @WithMockUser(username = "1", authorities = "LIBRARIAN")
    void exportThenChunkedImport_allThreeEntityTypes_roundTrip() throws Exception {
        // Step 1: Create one photo for each entity type
        createBookPhoto(testBook, "Tom Sawyer cover", 0);
        createAuthorPhoto(testAuthor, "Mark Twain portrait");
        createLoanPhoto(testLoan, "Checkout card");

        long originalPhotoCount = transactionTemplate.execute(status -> (long) photoRepository.findAll().size());
        assertEquals(3, originalPhotoCount, "Should have 3 photos before export");

        // Step 2: Export to ZIP — should contain entries for all three types
        MvcResult exportResult = mockMvc.perform(get("/api/photo-export"))
                .andExpect(status().isOk())
                .andReturn();

        byte[] exportedZipBytes = exportResult.getResponse().getContentAsByteArray();
        assertTrue(exportedZipBytes.length > 0, "Exported ZIP should not be empty");

        // Step 3: Verify ZIP contains entries for book, author, and loan
        boolean hasBook = false;
        boolean hasAuthor = false;
        boolean hasLoan = false;
        int zipFileCount = 0;

        try (ZipInputStream zis = new ZipInputStream(new ByteArrayInputStream(exportedZipBytes))) {
            ZipEntry entry;
            while ((entry = zis.getNextEntry()) != null) {
                String filename = entry.getName();
                zipFileCount++;
                if (filename.startsWith("book-")) hasBook = true;
                if (filename.startsWith("author-")) hasAuthor = true;
                if (filename.startsWith("loan-")) hasLoan = true;
            }
        }

        assertEquals(3, zipFileCount, "ZIP should contain 3 files (one per entity type)");
        assertTrue(hasBook, "ZIP should contain a book photo entry");
        assertTrue(hasAuthor, "ZIP should contain an author photo entry");
        assertTrue(hasLoan, "ZIP should contain a loan photo entry");

        // Step 4: Delete all photos (simulate restore scenario)
        transactionTemplate.executeWithoutResult(status -> photoRepository.deleteAll());
        assertEquals(0L, (long) transactionTemplate.execute(status -> (long) photoRepository.findAll().size()),
                "All photos should be deleted before import");

        // Step 5: Import via chunked endpoint
        ChunkUploadResultDto importResult = importZipChunked(exportedZipBytes);
        PhotoZipImportResultDto finalResult = importResult.getFinalResult();

        assertEquals(3, finalResult.getTotalFiles(), "Import should process 3 files");
        assertEquals(3, finalResult.getSuccessCount(), "All 3 photos should be imported successfully");
        assertEquals(0, finalResult.getFailureCount(), "No import failures expected");

        // Step 6: Verify each entity has its photo re-associated correctly
        transactionTemplate.executeWithoutResult(status -> {
            var restoredPhotos = photoRepository.findAll();
            assertEquals(3, restoredPhotos.size(), "All 3 photos should be restored");
        });

        // Verify book photo
        transactionTemplate.executeWithoutResult(status -> {
            var bookPhotos = photoRepository.findByBookIdOrderByPhotoOrder(testBook.getId());
            assertEquals(1, bookPhotos.size(), "Book should have 1 restored photo");
        });

        // Verify author photo
        transactionTemplate.executeWithoutResult(status -> {
            var authorPhotos = photoRepository.findByAuthorId(testAuthor.getId());
            assertEquals(1, authorPhotos.size(), "Author should have 1 restored photo");
        });

        // Verify loan photo (use non-LOB query to avoid OID access outside transaction)
        long loanPhotoCount = photoRepository.countByLoanId(testLoan.getId());
        assertEquals(1, loanPhotoCount, "Loan should have 1 restored photo");

        String loanPhotoChecksum = photoRepository.findFirstPhotoChecksumByLoanId(testLoan.getId());
        assertNotNull(loanPhotoChecksum, "Restored loan photo should have a checksum");
    }

    @Test
    @WithMockUser(username = "1", authorities = "LIBRARIAN")
    void exportThenChunkedImport_preservesImageContent() throws Exception {
        // Create a photo with specific image content
        Photo originalPhoto = createBookPhoto(testBook, "Test", 0);
        String originalChecksum = originalPhoto.getImageChecksum();
        assertNotNull(originalChecksum);

        // Export
        MvcResult exportResult = mockMvc.perform(get("/api/photo-export"))
                .andExpect(status().isOk())
                .andReturn();

        byte[] exportedZipBytes = exportResult.getResponse().getContentAsByteArray();

        // Delete photos
        transactionTemplate.executeWithoutResult(status -> photoRepository.deleteAll());

        // Import via chunked endpoint
        ChunkUploadResultDto result = importZipChunked(exportedZipBytes);
        assertEquals(1, result.getFinalResult().getSuccessCount());

        // Verify checksum matches (within transaction for OID LOB access)
        transactionTemplate.executeWithoutResult(status -> {
            var restoredPhotos = photoRepository.findByBookIdOrderByPhotoOrder(testBook.getId());
            assertEquals(1, restoredPhotos.size());
            assertEquals(originalChecksum, restoredPhotos.get(0).getImageChecksum(),
                    "Image checksum should match after round-trip");
        });
    }

    @Test
    @WithMockUser(username = "1", authorities = "LIBRARIAN")
    void importFromZipChunked_restoresMissingBytes_whenChecksumMatches() throws Exception {
        // Create a photo with known content and checksum
        Photo originalPhoto = createBookPhoto(testBook, "Test", 0);
        String originalChecksum = originalPhoto.getImageChecksum();
        assertNotNull(originalChecksum);

        // Export the photo to a ZIP
        MvcResult exportResult = mockMvc.perform(get("/api/photo-export"))
                .andExpect(status().isOk())
                .andReturn();
        byte[] exportedZipBytes = exportResult.getResponse().getContentAsByteArray();

        // Clear the image bytes but keep the checksum (simulating photo exported to Google Photos)
        originalPhoto.setImage(null);
        photoRepository.save(originalPhoto);

        // Verify bytes are gone
        assertFalse(photoRepository.hasImageData(originalPhoto.getId()));

        // Import the ZIP - should restore bytes even though checksum matches
        ChunkUploadResultDto result = importZipChunked(exportedZipBytes);
        assertEquals(1, result.getFinalResult().getSuccessCount(),
                "Should succeed (restore bytes) not skip");
        assertEquals(0, result.getFinalResult().getSkippedCount(),
                "Should not skip when bytes are missing");

        // Verify bytes were restored
        assertTrue(photoRepository.hasImageData(originalPhoto.getId()),
                "Image bytes should be restored");
    }

    // ===========================================
    // Long Title Tests (from branch-archive.json)
    // ===========================================

    /**
     * The 12 longest book titles from branch-archive.json, plus the shorter
     * "Catholic and Christian" variant to test prefix/exact match disambiguation.
     * These test that our filename sanitization and import matching handle real-world edge cases.
     */
    private static final String[] LONGEST_TITLES = {
        "Foundations of Coding: Theory and Applications of Error-Correcting Codes with an Introduction to Cryptography and Information Theory",
        "Sermons of St. Bernard on Advent & Christmas Including the Famous Treatise on the Incarnation Called \"Missus Est\"",
        "Butler's Lives of the Saints New Full Edition Supplement of New Saints and Blesseds Volume 1, c. 2",
        "Butler's Lives of the Saints New Full Edition Supplement of New Saints and Blesseds Volume 1, c. 3",
        "Butler's Lives of the Saints New Full Edition Supplement of New Saints and Blesseds Volume 1, c. 1",
        "Catholic and Christian: An Explanation of Commonly Misunderstood Catholic Beliefs, Study Guide",
        "Catholic and Christian: An Explanation of Commonly Misunderstood Catholic Beliefs",
        "Saint Stanislaus of Jesus and Mary Papczynski: The Life and Writings of the Marians' Founder",
        "Friendship with Jesus: Pope Benedict XVI Speaks to Children on Their First Holy Communion",
        "Drawing Stories from Around the World and a Sampling of European Handkerchief Stories",
        "Mother Angelica: The Remarkable Story of a Nun, Her Nerve, and a Network of Miracles",
        "To the Heart of the Matter: The 40-Day Companion to Live a Culture of Life",
        "Praying the Rosary: With the Joyful, Luminous, Sorrowful, & Glorious Mysteries"
    };

    /**
     * Invalid filename characters that must be sanitized: / \ : * ? " < > |
     */
    private static final String INVALID_FILENAME_CHARS = "/\\:*?\"<>|";

    @Test
    @WithMockUser(username = "1", authorities = "LIBRARIAN")
    void exportThenChunkedImport_longestTitles_roundTrip() throws Exception {
        // Create books with the 12 longest titles
        for (int i = 0; i < LONGEST_TITLES.length; i++) {
            Title book = new Title();
            book.setTitle(LONGEST_TITLES[i]);
            book.setAuthor(testAuthor);
            book = bookRepository.save(book);

            // Create a photo for each book
            Photo photo = new Photo();
            photo.setBook(book);
            photo.setImage(createDummyImage(50 + i, 50 + i)); // Slightly different images
            photo.setContentType("image/jpeg");
            photo.setPhotoOrder(0);
            photo.setImageChecksum(computeChecksum(photo.getImage()));
            photoRepository.save(photo);
        }

        // Verify we have photos for all titles
        assertEquals((long) LONGEST_TITLES.length, (long) transactionTemplate.execute(status -> (long) photoRepository.findAll().size()));

        // Export to ZIP
        MvcResult exportResult = mockMvc.perform(get("/api/photo-export"))
                .andExpect(status().isOk())
                .andReturn();

        byte[] exportedZipBytes = exportResult.getResponse().getContentAsByteArray();
        assertTrue(exportedZipBytes.length > 0, "ZIP should not be empty");

        // Verify all files are in the ZIP
        int fileCount = 0;
        try (ZipInputStream zis = new ZipInputStream(new ByteArrayInputStream(exportedZipBytes))) {
            ZipEntry entry;
            while ((entry = zis.getNextEntry()) != null) {
                String filename = entry.getName();
                // Verify filename doesn't contain invalid characters
                for (char c : INVALID_FILENAME_CHARS.toCharArray()) {
                    assertFalse(filename.contains(String.valueOf(c)),
                            "Filename should not contain '" + c + "': " + filename);
                }
                fileCount++;
            }
        }
        assertEquals(LONGEST_TITLES.length, fileCount, "Should have " + LONGEST_TITLES.length + " files in ZIP");

        // Delete all photos
        transactionTemplate.executeWithoutResult(status -> photoRepository.deleteAll());
        assertEquals(0L, (long) transactionTemplate.execute(status -> (long) photoRepository.findAll().size()));

        // Import via chunked endpoint
        ChunkUploadResultDto result = importZipChunked(exportedZipBytes);
        PhotoZipImportResultDto finalResult = result.getFinalResult();

        assertEquals(LONGEST_TITLES.length, finalResult.getSuccessCount());
        assertEquals(0, finalResult.getFailureCount());

        // Verify all photos were restored to the correct books (within transaction for OID LOB access)
        transactionTemplate.executeWithoutResult(status -> {
            var restoredPhotos = photoRepository.findAll();
            assertEquals(LONGEST_TITLES.length, restoredPhotos.size(), "All photos should be restored");

            // Verify each title got its photo back
            for (String title : LONGEST_TITLES) {
                Title book = bookRepository.findAll().stream()
                        .filter(b -> b.getTitle().equals(title))
                        .findFirst()
                        .orElseThrow(() -> new AssertionError("Title not found: " + title));
                var photos = photoRepository.findByBookIdOrderByPhotoOrder(book.getId());
                assertEquals(1, photos.size(), "Book should have 1 photo: " + title);
            }
        });
    }

    @Test
    void verifyAllTitles_noInvalidFilenameCharactersAfterSanitization() {
        // All titles that contain invalid filename characters (from branch-archive.json analysis)
        String[] titlesWithInvalidChars = {
            "Foundations of Coding: Theory and Applications of Error-Correcting Codes with an Introduction to Cryptography and Information Theory",
            "Sermons of St. Bernard on Advent & Christmas Including the Famous Treatise on the Incarnation Called \"Missus Est\"",
            "Catholic and Christian: An Explanation of Commonly Misunderstood Catholic Beliefs, Study Guide",
            "Saint Stanislaus of Jesus and Mary Papczynski: The Life and Writings of the Marians' Founder",
            "Friendship with Jesus: Pope Benedict XVI Speaks to Children on Their First Holy Communion",
            "Mother Angelica: The Remarkable Story of a Nun, Her Nerve, and a Network of Miracles",
            "Catholic and Christian: An Explanation of Commonly Misunderstood Catholic Beliefs",
            "Praying the Rosary: With the Joyful, Luminous, Sorrowful, & Glorious Mysteries",
            "To the Heart of the Matter: The 40-Day Companion to Live a Culture of Life",
            "Joy to the World: How Christ's Coming Changed Everything (and Still Does)",
            "More of the Holy Spirit: How to Keep the Fire Burning in Our Hearts",
            "The Adventures of Loupio, Volume 1: The Encounter and other stories",
            "The Adventures of Loupio, Volume 2: The Hunters and Other Stories",
            "Absolute Relativism: The New Dictatorship And What To Do About It",
            "The Discernment of Spirits: An Ignatian Guide for Everyday Living",
            "The Road to Bethlehem: Daily Meditations for Advent and Christmas",
            "Can You Find Jesus?: Introducing Your Child to the Gospel",
            "Our Lady of Guadalupe: Mother of the Civilization of Love",
            "Can You Find Saints?",
            "Code: Polonaise",
            "Mary: God's Yes to Man"
        };

        for (String title : titlesWithInvalidChars) {
            // Verify original title contains at least one invalid character
            boolean hasInvalidChar = false;
            for (char c : INVALID_FILENAME_CHARS.toCharArray()) {
                if (title.contains(String.valueOf(c))) {
                    hasInvalidChar = true;
                    break;
                }
            }
            assertTrue(hasInvalidChar, "Test title should contain invalid char: " + title);

            // Apply the same sanitization as PhotoExportService.sanitizeName()
            String sanitized = sanitizeName(title);

            // Verify sanitized name doesn't contain any invalid characters
            for (char c : INVALID_FILENAME_CHARS.toCharArray()) {
                assertFalse(sanitized.contains(String.valueOf(c)),
                        "Sanitized name should not contain '" + c + "': " + sanitized + " (from: " + title + ")");
            }

            // Verify sanitized name is not empty
            assertFalse(sanitized.isEmpty(), "Sanitized name should not be empty for: " + title);
        }
    }

    /**
     * Mirrors the sanitization logic from PhotoExportService.sanitizeName()
     */
    private String sanitizeName(String name) {
        if (name == null) return "unknown";
        return name
                .replaceAll("[/\\\\:*?\"<>|]+", "-")  // Replace invalid filename chars with dash
                .replaceAll("\\s+", " ")              // Normalize whitespace
                .trim()
                .replaceAll("^-+|-+$", "");           // Remove leading/trailing dashes
    }
}
