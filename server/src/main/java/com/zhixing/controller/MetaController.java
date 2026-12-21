package com.zhixing.controller;

import com.zhixing.common.R;
import com.zhixing.config.AppProperties;
import com.zhixing.dto.Vo;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class MetaController {

    private final AppProperties props;

    @GetMapping("/api/meta")
    public R<Vo.Meta> meta() {
        Vo.Meta meta = new Vo.Meta();
        meta.setAppName("知行");
        meta.setOpenRegister(props.isOpenRegister());
        return R.ok(meta);
    }
}
