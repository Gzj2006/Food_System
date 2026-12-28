INSERT INTO stores (id, name, is_open, min_order_fen, delivery_fee_fen) VALUES
    (7, '巷口饭铺', TRUE, 2000, 200),
    (8, '鲜汤面馆', TRUE, 1500, 300),
    (9, '四季茶铺', FALSE, 1200, 200);

INSERT INTO dishes (id, store_id, name, category, price_fen, stock, status, description) VALUES
    (42, 7, '鸡腿饭', '盖饭', 1800, 20, 'ON_SALE', '卤鸡腿配米饭和时蔬。'),
    (43, 7, '菌菇牛肉饭', '盖饭', 2200, 12, 'ON_SALE', '菌菇与牛肉片现炒。'),
    (44, 7, '桂花酸梅汤', '饮品', 600, 0, 'ON_SALE', '当日售罄。'),
    (45, 7, '红烧排骨饭', '盖饭', 2600, 8, 'OFF_SALE', '暂未上架。'),
    (51, 8, '番茄鸡蛋面', '汤面', 1600, 18, 'ON_SALE', '番茄汤底配手工面。'),
    (52, 8, '鲜肉小馄饨', '小吃', 1200, 15, 'ON_SALE', '薄皮鲜肉馅。'),
    (61, 9, '柠檬红茶', '饮品', 1200, 10, 'ON_SALE', '冷泡红茶加鲜柠檬。');
