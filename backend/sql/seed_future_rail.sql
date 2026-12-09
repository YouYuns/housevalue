-- 수도권 핵심 철도·GTX 호재 예정역 PostGIS 시드 (poi_place category = 'FUTURE_RAIL')
DELETE FROM poi_place WHERE category = 'FUTURE_RAIL';

INSERT INTO poi_place (category, name, sub_info, location) VALUES
-- GTX-A
('FUTURE_RAIL', 'GTX-A 운정중앙역', 'GTX-A', ST_SetSRID(ST_MakePoint(126.7429, 37.7176), 4326)),
('FUTURE_RAIL', 'GTX-A 킨텍스역', 'GTX-A', ST_SetSRID(ST_MakePoint(126.7458, 37.6690), 4326)),
('FUTURE_RAIL', 'GTX-A 대곡역', 'GTX-A', ST_SetSRID(ST_MakePoint(126.8110, 37.6317), 4326)),
('FUTURE_RAIL', 'GTX-A 연신내역', 'GTX-A', ST_SetSRID(ST_MakePoint(126.9211, 37.6190), 4326)),
('FUTURE_RAIL', 'GTX-A 서울역', 'GTX-A', ST_SetSRID(ST_MakePoint(126.9723, 37.5547), 4326)),
('FUTURE_RAIL', 'GTX-A 삼성역', 'GTX-A 복합환승센터', ST_SetSRID(ST_MakePoint(127.0631, 37.5089), 4326)),
('FUTURE_RAIL', 'GTX-A 수서역', 'GTX-A', ST_SetSRID(ST_MakePoint(127.1018, 37.4874), 4326)),
('FUTURE_RAIL', 'GTX-A 성남역', 'GTX-A', ST_SetSRID(ST_MakePoint(127.1208, 37.4117), 4326)),
('FUTURE_RAIL', 'GTX-A 구성역', 'GTX-A', ST_SetSRID(ST_MakePoint(127.1056, 37.2989), 4326)),
('FUTURE_RAIL', 'GTX-A 동탄역', 'GTX-A', ST_SetSRID(ST_MakePoint(127.0956, 37.2001), 4326)),
-- GTX-B
('FUTURE_RAIL', 'GTX-B 인천대입구역', 'GTX-B', ST_SetSRID(ST_MakePoint(126.6393, 37.3860), 4326)),
('FUTURE_RAIL', 'GTX-B 인천시청역', 'GTX-B', ST_SetSRID(ST_MakePoint(126.7052, 37.4563), 4326)),
('FUTURE_RAIL', 'GTX-B 부평역', 'GTX-B', ST_SetSRID(ST_MakePoint(126.7244, 37.4895), 4326)),
('FUTURE_RAIL', 'GTX-B 부천종합운동장역', 'GTX-B', ST_SetSRID(ST_MakePoint(126.7975, 37.5056), 4326)),
('FUTURE_RAIL', 'GTX-B 신도림역', 'GTX-B', ST_SetSRID(ST_MakePoint(126.8912, 37.5088), 4326)),
('FUTURE_RAIL', 'GTX-B 여의도역', 'GTX-B', ST_SetSRID(ST_MakePoint(126.9242, 37.5216), 4326)),
('FUTURE_RAIL', 'GTX-B 용산역', 'GTX-B', ST_SetSRID(ST_MakePoint(126.9648, 37.5299), 4326)),
('FUTURE_RAIL', 'GTX-B 청량리역', 'GTX-B·C 환승', ST_SetSRID(ST_MakePoint(127.0468, 37.5802), 4326)),
('FUTURE_RAIL', 'GTX-B 상봉역', 'GTX-B', ST_SetSRID(ST_MakePoint(127.0858, 37.5963), 4326)),
('FUTURE_RAIL', 'GTX-B 별내역', 'GTX-B', ST_SetSRID(ST_MakePoint(127.1271, 37.6419), 4326)),
-- GTX-C
('FUTURE_RAIL', 'GTX-C 의정부역', 'GTX-C', ST_SetSRID(ST_MakePoint(127.0459, 37.7384), 4326)),
('FUTURE_RAIL', 'GTX-C 창동역', 'GTX-C', ST_SetSRID(ST_MakePoint(127.0477, 37.6532), 4326)),
('FUTURE_RAIL', 'GTX-C 광운대역', 'GTX-C·역세권개발', ST_SetSRID(ST_MakePoint(127.0619, 37.6236), 4326)),
('FUTURE_RAIL', 'GTX-C 왕십리역', 'GTX-C', ST_SetSRID(ST_MakePoint(127.0378, 37.5613), 4326)),
('FUTURE_RAIL', 'GTX-C 양재역', 'GTX-C', ST_SetSRID(ST_MakePoint(127.0346, 37.4841), 4326)),
('FUTURE_RAIL', 'GTX-C 정부과천청사역', 'GTX-C', ST_SetSRID(ST_MakePoint(126.9896, 37.4265), 4326)),
('FUTURE_RAIL', 'GTX-C 인덕원역', 'GTX-C·월판선', ST_SetSRID(ST_MakePoint(126.9767, 37.3976), 4326)),
('FUTURE_RAIL', 'GTX-C 수원역', 'GTX-C', ST_SetSRID(ST_MakePoint(127.0001, 37.2659), 4326)),
-- 신안산선 / 월판선 / 동북선 / 위례신사선
('FUTURE_RAIL', '신안산선 구로디지털단지역', '신안산선', ST_SetSRID(ST_MakePoint(126.9015, 37.4853), 4326)),
('FUTURE_RAIL', '신안산선 광명역', '신안산선·월판선', ST_SetSRID(ST_MakePoint(126.8849, 37.4164), 4326)),
('FUTURE_RAIL', '월판선 판교역', '월판선', ST_SetSRID(ST_MakePoint(127.1112, 37.3948), 4326)),
('FUTURE_RAIL', '동북선 미아사거리역', '동북선', ST_SetSRID(ST_MakePoint(127.0301, 37.6132), 4326)),
('FUTURE_RAIL', '동북선 상계역', '동북선', ST_SetSRID(ST_MakePoint(127.0732, 37.6609), 4326)),
('FUTURE_RAIL', '위례신사선 학여울·삼성권', '위례신사선', ST_SetSRID(ST_MakePoint(127.0706, 37.4967), 4326)),
('FUTURE_RAIL', '신분당선 연장 호매실권', '신분당선 연장', ST_SetSRID(ST_MakePoint(126.9652, 37.2597), 4326));
