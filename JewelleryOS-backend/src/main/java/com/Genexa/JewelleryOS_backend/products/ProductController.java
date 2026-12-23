package com.Genexa.JewelleryOS_backend.products;

import com.Genexa.JewelleryOS_backend.common.ApiError;
import com.Genexa.JewelleryOS_backend.products.ProductManagementDtos.ProductImageDto;
import com.Genexa.JewelleryOS_backend.products.ProductManagementDtos.ProductManagementDto;
import com.Genexa.JewelleryOS_backend.products.ProductManagementDtos.ReceiveStockRequest;
import com.Genexa.JewelleryOS_backend.products.ProductManagementDtos.RemoveProductResponse;
import com.Genexa.JewelleryOS_backend.products.ProductManagementDtos.UpsertProductRequest;
import java.util.Map;
import com.Genexa.JewelleryOS_backend.products.ProductService.LoadedImageResource;
import com.Genexa.JewelleryOS_backend.security.AuthService;
import com.Genexa.JewelleryOS_backend.security.TenantPrincipal;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.util.List;
import java.util.concurrent.TimeUnit;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/products")
public class ProductController {

    private final ProductService productService;
    private final FirquiProductSyncService firquiProductSyncService;

    public ProductController(
        ProductService productService,
        FirquiProductSyncService firquiProductSyncService
    ) {
        this.productService = productService;
        this.firquiProductSyncService = firquiProductSyncService;
    }

    @GetMapping
    public List<ProductManagementDto> list(@RequestParam(name = "q", defaultValue = "") String query) {
        TenantPrincipal principal = AuthService.requirePrincipal();
        return productService.listProducts(principal, query);
    }

    @GetMapping("/{id}")
    public ProductManagementDto getById(@PathVariable Long id) {
        TenantPrincipal principal = AuthService.requirePrincipal();
        return productService.getProduct(principal, id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ProductManagementDto create(@Valid @RequestBody UpsertProductRequest request) {
        TenantPrincipal principal = AuthService.requirePrincipal();
        return productService.createProduct(principal, request);
    }

    @PutMapping("/{id}")
    public ProductManagementDto update(@PathVariable Long id, @Valid @RequestBody UpsertProductRequest request) {
        TenantPrincipal principal = AuthService.requirePrincipal();
        ProductManagementDto updated = productService.updateProduct(principal, id, request);
        firquiProductSyncService.trySync(principal.organizationId(), updated.id());
        return productService.getProduct(principal, updated.id());
    }

    @PostMapping("/{id}/stock")
    public ProductManagementDto receiveStock(@PathVariable Long id, @Valid @RequestBody ReceiveStockRequest request) {
        TenantPrincipal principal = AuthService.requirePrincipal();
        ProductManagementDto updated = productService.receiveStock(principal, id, request);
        firquiProductSyncService.trySync(principal.organizationId(), updated.id());
        return productService.getProduct(principal, updated.id());
    }

    @PostMapping(value = "/{id}/images", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public ProductImageDto uploadImage(
        @PathVariable Long id,
        @RequestParam("role") ProductImageRole role,
        @RequestParam(name = "slot", required = false) Integer slot,
        @RequestParam("file") MultipartFile file
    ) {
        TenantPrincipal principal = AuthService.requirePrincipal();
        ProductImageDto saved = productService.uploadImage(principal, id, role, slot, file);
        firquiProductSyncService.trySync(principal.organizationId(), id);
        return saved;
    }

    @DeleteMapping("/{id}/images/{imageId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteImage(@PathVariable Long id, @PathVariable Long imageId) {
        TenantPrincipal principal = AuthService.requirePrincipal();
        productService.deleteImage(principal, id, imageId);
        firquiProductSyncService.trySync(principal.organizationId(), id);
    }

    @PostMapping("/{id}/sync-firqui")
    public ProductManagementDto syncToFirqui(@PathVariable Long id) {
        TenantPrincipal principal = AuthService.requirePrincipal();
        firquiProductSyncService.trySync(principal.organizationId(), id);
        return productService.getProductAnyState(principal, id);
    }

    @DeleteMapping("/{id}")
    public RemoveProductResponse remove(@PathVariable Long id) {
        TenantPrincipal principal = AuthService.requirePrincipal();
        RemoveProductResponse removed = productService.removeProduct(principal, id);
        if (removed.firquiSyncStatus() == FirquiSyncStatus.PENDING_REMOVAL) {
            firquiProductSyncService.trySyncRemoval(principal.organizationId(), id);
            return productService.getRemovalStatus(principal, id);
        }
        return removed;
    }

    @PostMapping("/firqui/retry-pending")
    public Map<String, Integer> retryPendingFirquiSyncs() {
        TenantPrincipal principal = AuthService.requirePrincipal();
        int processed = firquiProductSyncService.retryPendingSyncs(principal.organizationId());
        return Map.of("processed", processed);
    }

    @GetMapping("/images/{imageId}")
    public ResponseEntity<Resource> getImage(@PathVariable Long imageId) {
        LoadedImageResource loaded = productService.loadImage(imageId);
        MediaType mediaType = MediaType.parseMediaType(loaded.metadata().getContentType());
        return ResponseEntity.ok()
            .contentType(mediaType)
            .cacheControl(CacheControl.maxAge(7, TimeUnit.DAYS).cachePublic())
            .body(loaded.resource());
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ResponseEntity<ApiError> handleMaxUpload(MaxUploadSizeExceededException ex, HttpServletRequest req) {
        return ResponseEntity.badRequest().body(ApiError.of(
            HttpStatus.BAD_REQUEST.value(),
            "Bad Request",
            "IMAGE_TOO_LARGE",
            "Uploaded image exceeds the maximum allowed size of 5 MB.",
            req.getRequestURI()
        ));
    }
}
