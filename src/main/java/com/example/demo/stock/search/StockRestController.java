package com.example.demo.stock.search;

import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class StockRestController {

    private final StockMasterService stockMasterService;

    /** 전체 종목 목록(JSON). */
    @GetMapping("/api/stocks/all")
    public List<StockInfo> all() {
        return stockMasterService.getAllStocks();
    }
}
