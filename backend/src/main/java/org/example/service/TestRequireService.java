package org.example.service;

import org.example.common.Result;

public interface TestRequireService {
    Result listOptions();
    Result addRequire(String content, String recorder);
    Result updateRequire(String oldContent, String content);
    Result deleteRequire(String content);
    Result searchRequires(String keyword, String recorder, int page, int size);
    void ensureTable();
}
