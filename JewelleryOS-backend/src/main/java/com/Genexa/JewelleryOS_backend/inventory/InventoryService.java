package com.Genexa.JewelleryOS_backend.inventory;

import com.Genexa.JewelleryOS_backend.common.ResourceNotFoundException;
import com.Genexa.JewelleryOS_backend.goldrates.GoldRate;
import com.Genexa.JewelleryOS_backend.goldrates.GoldRateService;
import com.Genexa.JewelleryOS_backend.organization.Organization;
import com.Genexa.JewelleryOS_backend.organization.OrganizationRepository;
import com.Genexa.JewelleryOS_backend.products.Product;
import com.Genexa.JewelleryOS_backend.products.ProductRepository;
import com.Genexa.JewelleryOS_backend.products.ProductStatus;
import com.Genexa.JewelleryOS_backend.sales.BillingCalculationService;
import com.Genexa.JewelleryOS_backend.sales.BillingCalculationService.LineCalculation;
import com.Genexa.JewelleryOS_backend.security.TenantPrincipal;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class InventoryService {

    private final ProductRepository productRepository;
    private final GoldRateService goldRateService;
    private final OrganizationRepository organizationRepository;
    private final BillingCalculationService calculationService;

    public InventoryService(
        ProductRepository productRepository,
        GoldRateService goldRateService,
        OrganizationRepository organizationRepository,
        BillingCalculationService calculationService
    ) {
        this.productRepository = productRepository;
        this.goldRateService = goldRateService;
        this.organizationRepository = organizationRepository;
        this.calculationService = calculationService;
    }

    @Transactional(readOnly = true)
    public List<ProductDto> listItems(TenantPrincipal principal) {
        Organization org = organizationRepository.findByIdAndActiveTrue(principal.organizationId())
            .orElseThrow(() -> new ResourceNotFoundException("Organization not found"));
        Map<String, GoldRate> rates = goldRateService.getCurrentRateMap(principal.organizationId());
        return productRepository
            .findByOrganizationIdAndBranchIdAndActiveTrueOrderBySkuAsc(principal.organizationId(), principal.branchId())
            .stream()
            .filter(p -> p.getStatus() != ProductStatus.DRAFT && p.getStatus() != ProductStatus.ARCHIVED)
            .map(p -> toDto(p, rates, org.getGstRatePct()))
            .toList();
    }

    @Transactional(readOnly = true)
    public List<ProductDto> searchItems(TenantPrincipal principal, String query) {
        String q = query == null ? "" : query.trim();
        if (q.isEmpty()) {
            return listItems(principal);
        }
        Organization org = organizationRepository.findByIdAndActiveTrue(principal.organizationId())
            .orElseThrow(() -> new ResourceNotFoundException("Organization not found"));
        Map<String, GoldRate> rates = goldRateService.getCurrentRateMap(principal.organizationId());
        return productRepository
            .search(principal.organizationId(), principal.branchId(), q)
            .stream()
            .filter(p -> p.getStatus() != ProductStatus.DRAFT && p.getStatus() != ProductStatus.ARCHIVED)
            .map(p -> toDto(p, rates, org.getGstRatePct()))
            .toList();
    }

    @Transactional(readOnly = true)
    public ProductDto getBySkuOrBarcode(TenantPrincipal principal, String skuOrBarcode) {
        String code = skuOrBarcode == null ? "" : skuOrBarcode.trim();
        Product product = productRepository.findBySkuOrBarcode(principal.organizationId(), principal.branchId(), code)
            .orElseThrow(() -> new ResourceNotFoundException("No product found with SKU or barcode: " + code));
        Organization org = organizationRepository.findByIdAndActiveTrue(principal.organizationId())
            .orElseThrow(() -> new ResourceNotFoundException("Organization not found"));
        Map<String, GoldRate> rates = goldRateService.getCurrentRateMap(principal.organizationId());
        return toDto(product, rates, org.getGstRatePct());
    }

    private ProductDto toDto(Product product, Map<String, GoldRate> rates, BigDecimal orgGstPct) {
        GoldRate rate = rates.get(product.getPurityCode().toUpperCase());
        if (rate == null) {
            throw new ResourceNotFoundException("Current gold rate missing for purity " + product.getPurityCode());
        }
        BigDecimal gstPct = product.getTaxRatePercent() != null ? product.getTaxRatePercent() : orgGstPct;
        LineCalculation calc = calculationService.calculateLine(product, rate.getRatePerGram(), BigDecimal.ZERO, gstPct, 1);
        return new ProductDto(
            product.getId(),
            product.getSku(),
            product.getBarcode(),
            product.getName(),
            product.getCategory(),
            product.getMetalType(),
            product.getPurityCode(),
            calc.grossWeight(),
            calc.stoneWeight(),
            calc.netWeight(),
            product.getAvailableQty(),
            product.getReorderLevel(),
            calc.goldRate(),
            calc.makingChargePerGram(),
            calc.wastagePercent(),
            calc.stoneCharges(),
            calc.additionalCharges(),
            calc.gstPercent(),
            calc.metalAmount(),
            calc.makingAmount(),
            calc.wastageAmount(),
            calc.unitSubtotal(),
            calc.unitGst(),
            calc.unitRoundOff(),
            calc.unitTotal(),
            product.getHsnCode()
        );
    }
}
