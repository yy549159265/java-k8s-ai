package com.k8s.ai.api;

import lombok.Data;

import java.util.List;

@Data
public class PageResult<T> {
    private List<T> items;         // 实际数据
    private Pagination pagination; // 分页信息

    @Data
    public static class Pagination {
        private int pageNo;
        private int pageSize;
        private int total;
        private int totalPage;
    }
}
