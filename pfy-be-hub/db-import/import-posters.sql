-- PosterForYou: import 92 posters from the old project (poster_rows.json).
-- Run in Supabase -> SQL Editor. Safe to run twice: posters whose image is already imported are skipped.
-- Defaults you can change below: sizes A4/A3/A2, stock 50, not featured, price as exported (90.00).
--
-- STEP 1: put the email of a SELLER (or admin) account you registered in the app on the next line.
DO $$
DECLARE
  seller_email text := 'CHANGE_ME@example.com';
  seller bigint;
  inserted int;
BEGIN
  SELECT id INTO seller FROM pfy.users WHERE email = lower(seller_email) AND role IN ('seller', 'admin');
  IF seller IS NULL THEN
    RAISE EXCEPTION 'No seller/admin account with email % in pfy.users. Register one in the app first (role: seller).', seller_email;
  END IF;

  INSERT INTO pfy.products
    (seller_id, title, description, price, category, images_json, sizes_json, tags_csv, stock,
     rating_sum, review_count, rating, is_active, is_featured, deleted, created_at, updated_at)
  SELECT seller, v.title, v.title, v.price::numeric, v.category, v.img, '["A4","A3","A2"]', v.tags, 50,
         0, 0, 0, TRUE, FALSE, FALSE, v.created::timestamp, v.created::timestamp
  FROM (VALUES
    ('Nike - Poster', '90.00', 'aesthetic', '["https://jsjnmpwlnufvciptyltq.supabase.co/storage/v1/object/public/posters/1746972485027_Nike%20-%20Poster.jpeg"]', ',aesthetic,', '2025-05-11 14:08:05'),
    ('Addidas - 001', '90.00', 'aesthetic', '["https://jsjnmpwlnufvciptyltq.supabase.co/storage/v1/object/public/posters/1746972485014_Addidas%20-%20001.jpeg"]', ',aesthetic,', '2025-05-11 14:08:05'),
    ('Aestheic Room', '90.00', 'aesthetic', '["https://jsjnmpwlnufvciptyltq.supabase.co/storage/v1/object/public/posters/1746972485016_Aestheic%20Room.jpeg"]', ',aesthetic,', '2025-05-11 14:08:05'),
    ('Toyota - Supra', '90.00', 'cars', '["https://jsjnmpwlnufvciptyltq.supabase.co/storage/v1/object/public/posters/1746972485035_Toyota%20-%20Supra.jpeg"]', ',cars,', '2025-05-11 14:08:05'),
    ('New York Sky Poster', '90.00', 'city', '["https://jsjnmpwlnufvciptyltq.supabase.co/storage/v1/object/public/posters/1746972485036_New%20York%20Sky%20Poster.jpeg"]', ',city,', '2025-05-11 14:08:05'),
    ('Aesthetic - 11', '90.00', 'aesthetic', '["https://jsjnmpwlnufvciptyltq.supabase.co/storage/v1/object/public/posters/1746972485018_Aesthetic%20-%2011.jpeg"]', ',aesthetic,', '2025-05-11 14:08:06'),
    ('Aesthetic - 3', '90.00', 'aesthetic', '["https://jsjnmpwlnufvciptyltq.supabase.co/storage/v1/object/public/posters/1746972485021_Aesthetic%20-%203.jpeg"]', ',aesthetic,', '2025-05-11 14:08:06'),
    ('Van - Aesthetic', '90.00', 'aesthetic', '["https://jsjnmpwlnufvciptyltq.supabase.co/storage/v1/object/public/posters/1746972485028_Van%20-%20Aesthetic.jpeg"]', ',aesthetic,', '2025-05-11 14:08:06'),
    ('DeadPool', '90.00', 'movies', '["https://jsjnmpwlnufvciptyltq.supabase.co/storage/v1/object/public/posters/1746972485044_DeadPool.jpeg"]', ',movies,', '2025-05-11 14:08:06'),
    ('Porsche GT-3 RS Poster', '90.00', 'cars', '["https://jsjnmpwlnufvciptyltq.supabase.co/storage/v1/object/public/posters/1746972485033_Porsche%20GT-3%20RS%20Poster.jpeg"]', ',cars,', '2025-05-11 14:08:06'),
    ('Abstract', '90.00', 'aesthetic', '["https://jsjnmpwlnufvciptyltq.supabase.co/storage/v1/object/public/posters/1746972485013_Abstract.jpeg"]', ',aesthetic,', '2025-05-11 14:08:06'),
    ('Adidas - Shoes', '90.00', 'aesthetic', '["https://jsjnmpwlnufvciptyltq.supabase.co/storage/v1/object/public/posters/1746972485015_Adidas%20-%20Shoes.jpeg"]', ',aesthetic,', '2025-05-11 14:08:06'),
    ('Aesthetic - 009', '90.00', 'aesthetic', '["https://jsjnmpwlnufvciptyltq.supabase.co/storage/v1/object/public/posters/1746972485017_Aesthetic%20-%20009.jpeg"]', ',aesthetic,', '2025-05-11 14:08:06'),
    ('Street - city', '90.00', 'city', '["https://jsjnmpwlnufvciptyltq.supabase.co/storage/v1/object/public/posters/1746972485038_Street%20-%20city.jpeg"]', ',city,', '2025-05-11 14:08:06'),
    ('Minecraft - Game Poster', '90.00', 'games', '["https://jsjnmpwlnufvciptyltq.supabase.co/storage/v1/object/public/posters/1746972485042_Minecraft%20-%20Game%20Poster.jpeg"]', ',games,', '2025-05-11 14:08:06'),
    ('London', '90.00', 'city', '["https://jsjnmpwlnufvciptyltq.supabase.co/storage/v1/object/public/posters/1746972485037_London.jpeg"]', ',city,', '2025-05-11 14:08:06'),
    ('Breaking Bad', '90.00', 'movies', '["https://jsjnmpwlnufvciptyltq.supabase.co/storage/v1/object/public/posters/1746972485045_Breaking%20Bad.jpeg"]', ',movies,', '2025-05-11 14:08:06'),
    ('GTA Game Poster', '90.00', 'games', '["https://jsjnmpwlnufvciptyltq.supabase.co/storage/v1/object/public/posters/1746972485040_GTA%20Game%20Poster.jpeg"]', ',games,', '2025-05-11 14:08:06'),
    ('Anime Sword', '90.00', 'anime', '["https://jsjnmpwlnufvciptyltq.supabase.co/storage/v1/object/public/posters/1746972485029_Anime%20Sword.jpeg"]', ',anime,', '2025-05-11 14:08:06'),
    ('Earth', '90.00', 'aesthetic', '["https://jsjnmpwlnufvciptyltq.supabase.co/storage/v1/object/public/posters/1746972485025_Earth.jpeg"]', ',aesthetic,', '2025-05-11 14:08:06'),
    ('Music - 002', '90.00', 'music', '["https://jsjnmpwlnufvciptyltq.supabase.co/storage/v1/object/public/posters/1746972485060_Music%20-%20002.JPG"]', ',music,', '2025-05-11 14:08:06'),
    ('Music - Retro - Poster', '90.00', 'music', '["https://jsjnmpwlnufvciptyltq.supabase.co/storage/v1/object/public/posters/1746972485061_Music%20-%20Retro%20-%20Poster.jpeg"]', ',music,', '2025-05-11 14:08:06'),
    ('Reyna - Valorant- Poster', '90.00', 'games', '["https://jsjnmpwlnufvciptyltq.supabase.co/storage/v1/object/public/posters/1746972485043_Reyna%20-%20Valorant-%20Poster.jpeg"]', ',games,', '2025-05-11 14:08:06'),
    ('SkyLine - Nissan - Poster', '90.00', 'cars', '["https://jsjnmpwlnufvciptyltq.supabase.co/storage/v1/object/public/posters/1746972485034_SkyLine%20-%20Nissan%20-%20Poster.jpeg"]', ',cars,', '2025-05-11 14:08:06'),
    ('Naruto - Anime', '90.00', 'anime', '["https://jsjnmpwlnufvciptyltq.supabase.co/storage/v1/object/public/posters/1746972485033_Naruto%20-%20Anime.jpeg"]', ',anime,', '2025-05-11 14:08:06'),
    ('SpiderMan Across Multiverse', '90.00', 'movies', '["https://jsjnmpwlnufvciptyltq.supabase.co/storage/v1/object/public/posters/1746972485056_SpiderMan%20Across%20Multiverse.jpeg"]', ',movies,', '2025-05-11 14:08:06'),
    ('City - 2', '90.00', 'city', '["https://jsjnmpwlnufvciptyltq.supabase.co/storage/v1/object/public/posters/1746972485035_City%20-%202.jpeg"]', ',city,', '2025-05-11 14:08:06'),
    ('City', '90.00', 'city', '["https://jsjnmpwlnufvciptyltq.supabase.co/storage/v1/object/public/posters/1746972485036_City.jpeg"]', ',city,', '2025-05-11 14:08:06'),
    ('New York', '90.00', 'city', '["https://jsjnmpwlnufvciptyltq.supabase.co/storage/v1/object/public/posters/1746972485038_New%20York.jpeg"]', ',city,', '2025-05-11 14:08:06'),
    ('Nirvana - Poster', '90.00', 'music', '["https://jsjnmpwlnufvciptyltq.supabase.co/storage/v1/object/public/posters/1746972485063_Nirvana%20-%20Poster.jpeg"]', ',music,', '2025-05-11 14:08:06'),
    ('Music - 003', '90.00', 'music', '["https://jsjnmpwlnufvciptyltq.supabase.co/storage/v1/object/public/posters/1746972485061_Music%20-%20003.JPG"]', ',music,', '2025-05-11 14:08:07'),
    ('Art', '90.00', 'aesthetic', '["https://jsjnmpwlnufvciptyltq.supabase.co/storage/v1/object/public/posters/1746972485024_Art.JPG"]', ',aesthetic,', '2025-05-11 14:08:07'),
    ('Zoro', '90.00', 'anime', '["https://jsjnmpwlnufvciptyltq.supabase.co/storage/v1/object/public/posters/1746972485033_Zoro.JPG"]', ',anime,', '2025-05-11 14:08:07'),
    ('DEFINITELY DIE FOR YOU - Music', '90.00', 'music', '["https://jsjnmpwlnufvciptyltq.supabase.co/storage/v1/object/public/posters/1746972485059_DEFINITELY%20DIE%20FOR%20YOU%20-%20Music.jpeg"]', ',music,', '2025-05-11 14:08:07'),
    ('Goku - Anime', '90.00', 'anime', '["https://jsjnmpwlnufvciptyltq.supabase.co/storage/v1/object/public/posters/1746972485029_Goku%20-%20Anime.jpeg"]', ',anime,', '2025-05-11 14:08:07'),
    ('Dunkirk - Movie', '90.00', 'movies', '["https://jsjnmpwlnufvciptyltq.supabase.co/storage/v1/object/public/posters/1746972485045_Dunkirk%20-%20Movie.jpeg"]', ',movies,', '2025-05-11 14:08:07'),
    ('Us 2019 - Movie', '90.00', 'movies', '["https://jsjnmpwlnufvciptyltq.supabase.co/storage/v1/object/public/posters/1746972485058_Us%202019%20-%20Movie.jpeg"]', ',movies,', '2025-05-11 14:08:07'),
    ('Game - Valorant - Omen', '90.00', 'games', '["https://jsjnmpwlnufvciptyltq.supabase.co/storage/v1/object/public/posters/1746972485042_Game%20-%20Valorant%20-%20Omen.jpeg"]', ',games,', '2025-05-11 14:08:07'),
    ('God Father - 1', '90.00', 'movies', '["https://jsjnmpwlnufvciptyltq.supabase.co/storage/v1/object/public/posters/1746972485046_God%20Father%20-%201.JPG"]', ',movies,', '2025-05-11 14:08:07'),
    ('Call of Duty 4: Modern Warfare - Game', '90.00', 'games', '["https://jsjnmpwlnufvciptyltq.supabase.co/storage/v1/object/public/posters/1746972485041_Call%20of%20Duty%204_%20Modern%20Warfare%20-%20Game.jpeg"]', ',games,', '2025-05-11 14:08:07'),
    ('God Father - Movie', '90.00', 'movies', '["https://jsjnmpwlnufvciptyltq.supabase.co/storage/v1/object/public/posters/1746972485047_God%20Father%20-%20Movie.jpeg"]', ',movies,', '2025-05-11 14:08:07'),
    ('Aesthetic - 18', '90.00', 'aesthetic', '["https://jsjnmpwlnufvciptyltq.supabase.co/storage/v1/object/public/posters/1746972485019_Aesthetic%20-%2018.JPG"]', ',aesthetic,', '2025-05-11 14:08:07'),
    ('Luffy Gear 5 Wanted Poster HD', '90.00', 'anime', '["https://jsjnmpwlnufvciptyltq.supabase.co/storage/v1/object/public/posters/1746972485031_Luffy%20Gear%205%20Wanted%20Poster%20HD.jpeg"]', ',anime,', '2025-05-11 14:08:07'),
    ('Mars', '90.00', 'aesthetic', '["https://jsjnmpwlnufvciptyltq.supabase.co/storage/v1/object/public/posters/1746972485025_Mars.jpeg"]', ',aesthetic,', '2025-05-11 14:08:07'),
    ('Patrik', '90.00', 'movies', '["https://jsjnmpwlnufvciptyltq.supabase.co/storage/v1/object/public/posters/1746972485053_Patrik.jpeg"]', ',movies,', '2025-05-11 14:08:07'),
    ('Aesthetic - 8', '90.00', 'aesthetic', '["https://jsjnmpwlnufvciptyltq.supabase.co/storage/v1/object/public/posters/1746972485023_Aesthetic%20-%208.jpeg"]', ',aesthetic,', '2025-05-11 14:08:07'),
    ('Fight Club', '90.00', 'movies', '["https://jsjnmpwlnufvciptyltq.supabase.co/storage/v1/object/public/posters/1746972485046_Fight%20Club.jpeg"]', ',movies,', '2025-05-11 14:08:07'),
    ('Saturn - Aestheic', '90.00', 'aesthetic', '["https://jsjnmpwlnufvciptyltq.supabase.co/storage/v1/object/public/posters/1746972485028_Saturn%20-%20Aestheic.jpeg"]', ',aesthetic,', '2025-05-11 14:08:07'),
    ('Timeless Vintage Art Poster', '90.00', 'music', '["https://jsjnmpwlnufvciptyltq.supabase.co/storage/v1/object/public/posters/1746972485064_Timeless%20Vintage%20Art%20Poster.jpeg"]', ',music,', '2025-05-11 14:08:07'),
    ('Nike - Poster -2', '90.00', 'aesthetic', '["https://jsjnmpwlnufvciptyltq.supabase.co/storage/v1/object/public/posters/1746972485027_Nike%20-%20Poster%20-2.jpeg"]', ',aesthetic,', '2025-05-11 14:08:07'),
    ('Aesthetic - 4', '90.00', 'aesthetic', '["https://jsjnmpwlnufvciptyltq.supabase.co/storage/v1/object/public/posters/1746972485022_Aesthetic%20-%204.jpeg"]', ',aesthetic,', '2025-05-11 14:08:07'),
    ('Japanese Stree', '90.00', 'city', '["https://jsjnmpwlnufvciptyltq.supabase.co/storage/v1/object/public/posters/1746972485036_Japanese%20Stree.jpeg"]', ',city,', '2025-05-11 14:08:07'),
    ('inception movie poster', '90.00', 'movies', '["https://jsjnmpwlnufvciptyltq.supabase.co/storage/v1/object/public/posters/1746972485058_inception%20movie%20poster.jpeg"]', ',movies,', '2025-05-11 14:08:07'),
    ('Music - 001', '90.00', 'music', '["https://jsjnmpwlnufvciptyltq.supabase.co/storage/v1/object/public/posters/1746972485060_Music%20-%20001.JPG"]', ',music,', '2025-05-11 14:08:07'),
    ('Luffy - Anime - One Piece', '90.00', 'anime', '["https://jsjnmpwlnufvciptyltq.supabase.co/storage/v1/object/public/posters/1746972485030_Luffy%20-%20Anime%20-%20One%20Piece.JPG"]', ',anime,', '2025-05-11 14:08:07'),
    ('Seven - Movie', '90.00', 'movies', '["https://jsjnmpwlnufvciptyltq.supabase.co/storage/v1/object/public/posters/1746972485053_Seven%20-%20Movie.JPG"]', ',movies,', '2025-05-11 14:08:07'),
    ('Strangers Things', '90.00', 'movies', '["https://jsjnmpwlnufvciptyltq.supabase.co/storage/v1/object/public/posters/1746972485057_Strangers%20Things.jpeg"]', ',movies,', '2025-05-11 14:08:07'),
    ('Titanic', '90.00', 'movies', '["https://jsjnmpwlnufvciptyltq.supabase.co/storage/v1/object/public/posters/1746972485057_Titanic.jpeg"]', ',movies,', '2025-05-11 14:08:07'),
    ('Music reggae Poster', '90.00', 'music', '["https://jsjnmpwlnufvciptyltq.supabase.co/storage/v1/object/public/posters/1746972485061_Music%20reggae%20Poster.jpeg"]', ',music,', '2025-05-11 14:08:07'),
    ('Joker - Movie - 2019', '90.00', 'movies', '["https://jsjnmpwlnufvciptyltq.supabase.co/storage/v1/object/public/posters/1746972485050_Joker%20-%20Movie%20-%202019.JPG"]', ',movies,', '2025-05-11 14:08:07'),
    ('Spider Man - 002', '90.00', 'movies', '["https://jsjnmpwlnufvciptyltq.supabase.co/storage/v1/object/public/posters/1746972485054_Spider%20Man%20-%20002.JPG"]', ',movies,', '2025-05-11 14:08:07'),
    ('Last of Us - Game- Movie', '90.00', 'movies', '["https://jsjnmpwlnufvciptyltq.supabase.co/storage/v1/object/public/posters/1746972485051_Last%20of%20Us%20-%20Game-%20Movie.jpeg"]', ',movies,', '2025-05-11 14:08:07'),
    ('Art Tom - Jerry Poster', '90.00', 'aesthetic', '["https://jsjnmpwlnufvciptyltq.supabase.co/storage/v1/object/public/posters/1746972485023_Art%20Tom%20-%20Jerry%20Poster.jpeg"]', ',aesthetic,', '2025-05-11 14:08:07'),
    ('Reyna - Valorant - Game', '90.00', 'games', '["https://jsjnmpwlnufvciptyltq.supabase.co/storage/v1/object/public/posters/1746972485044_Reyna%20-%20Valorant%20-%20Game.jpeg"]', ',games,', '2025-05-11 14:08:07'),
    ('Irom Man Poster', '90.00', 'movies', '["https://jsjnmpwlnufvciptyltq.supabase.co/storage/v1/object/public/posters/1746972485051_Irom%20Man%20Poster.jpeg"]', ',movies,', '2025-05-11 14:08:07'),
    ('Last of Us- Game', '90.00', 'games', '["https://jsjnmpwlnufvciptyltq.supabase.co/storage/v1/object/public/posters/1746972485043_Last%20of%20Us-%20Game.jpeg"]', ',games,', '2025-05-11 14:08:07'),
    ('Nike - Aesthetic', '90.00', 'aesthetic', '["https://jsjnmpwlnufvciptyltq.supabase.co/storage/v1/object/public/posters/1746972485026_Nike%20-%20Aesthetic.jpeg"]', ',aesthetic,', '2025-05-11 14:08:07'),
    ('Tokyo', '90.00', 'city', '["https://jsjnmpwlnufvciptyltq.supabase.co/storage/v1/object/public/posters/1746972485040_Tokyo.jpeg"]', ',city,', '2025-05-11 14:08:07'),
    ('Nirvana Rock Band Poster - Retro Vintage Style', '90.00', 'music', '["https://jsjnmpwlnufvciptyltq.supabase.co/storage/v1/object/public/posters/1746972485064_Nirvana%20Rock%20Band%20Poster%20-%20Retro%20Vintage%20Style.jpeg"]', ',music,', '2025-05-11 14:08:07'),
    ('Interstellar', '90.00', 'movies', '["https://jsjnmpwlnufvciptyltq.supabase.co/storage/v1/object/public/posters/1746972485050_Interstellar.jpeg"]', ',movies,', '2025-05-11 14:08:07'),
    ('Game', '90.00', 'games', '["https://jsjnmpwlnufvciptyltq.supabase.co/storage/v1/object/public/posters/1746972485041_Game.jpeg"]', ',games,', '2025-05-11 14:08:07'),
    ('Spider Man Miles Morales - 2', '90.00', 'movies', '["https://jsjnmpwlnufvciptyltq.supabase.co/storage/v1/object/public/posters/1746972485055_Spider%20Man%20Miles%20Morales%20-%202.jpeg"]', ',movies,', '2025-05-11 14:08:07'),
    ('Tokyo Street night', '90.00', 'city', '["https://jsjnmpwlnufvciptyltq.supabase.co/storage/v1/object/public/posters/1746972485039_Tokyo%20Street%20night.jpeg"]', ',city,', '2025-05-11 14:08:07'),
    ('Spider Man Comic - 1', '90.00', 'movies', '["https://jsjnmpwlnufvciptyltq.supabase.co/storage/v1/object/public/posters/1746972485054_Spider%20Man%20Comic%20-%201.jpeg"]', ',movies,', '2025-05-11 14:08:07'),
    ('Car Explosion - Poster', '90.00', 'cars', '["https://jsjnmpwlnufvciptyltq.supabase.co/storage/v1/object/public/posters/1746972485034_Car%20Explosion%20-%20Poster.jpeg"]', ',cars,', '2025-05-11 14:08:07'),
    ('Nirvana Kurt Cobain Poster', '90.00', 'music', '["https://jsjnmpwlnufvciptyltq.supabase.co/storage/v1/object/public/posters/1746972485063_Nirvana%20Kurt%20Cobain%20Poster.jpeg"]', ',music,', '2025-05-11 14:08:07'),
    ('IRONMAN Poster', '90.00', 'movies', '["https://jsjnmpwlnufvciptyltq.supabase.co/storage/v1/object/public/posters/1746972485049_IRONMAN%20Poster.jpeg"]', ',movies,', '2025-05-11 14:08:07'),
    ('Aesthetic', '90.00', 'aesthetic', '["https://jsjnmpwlnufvciptyltq.supabase.co/storage/v1/object/public/posters/1746972485024_Aesthetic.jpeg"]', ',aesthetic,', '2025-05-11 14:08:07'),
    ('game of thrones', '90.00', 'movies', '["https://jsjnmpwlnufvciptyltq.supabase.co/storage/v1/object/public/posters/1746972485057_game%20of%20thrones.jpeg"]', ',movies,', '2025-05-11 14:08:07'),
    ('Luffy Gear 5 - Anime', '90.00', 'anime', '["https://jsjnmpwlnufvciptyltq.supabase.co/storage/v1/object/public/posters/1746972485032_Luffy%20Gear%205%20-%20Anime.JPG"]', ',anime,', '2025-05-11 14:08:07'),
    ('Luffy - Aestheic - Anime', '90.00', 'anime', '["https://jsjnmpwlnufvciptyltq.supabase.co/storage/v1/object/public/posters/1746972485031_Luffy%20-%20Aestheic%20-%20Anime.JPG"]', ',anime,', '2025-05-11 14:08:07'),
    ('Spider Man Game', '90.00', 'movies', '["https://jsjnmpwlnufvciptyltq.supabase.co/storage/v1/object/public/posters/1746972485055_Spider%20Man%20Game.jpeg"]', ',movies,', '2025-05-11 14:08:07'),
    ('Rock - Music', '90.00', 'music', '["https://jsjnmpwlnufvciptyltq.supabase.co/storage/v1/object/public/posters/1746972485064_Rock%20-%20Music.jpeg"]', ',music,', '2025-05-11 14:08:07'),
    ('Tokyo at Night', '90.00', 'city', '["https://jsjnmpwlnufvciptyltq.supabase.co/storage/v1/object/public/posters/1746972485039_Tokyo%20at%20Night.jpeg"]', ',city,', '2025-05-11 14:08:07'),
    ('Saturn - Planet', '90.00', 'aesthetic', '["https://jsjnmpwlnufvciptyltq.supabase.co/storage/v1/object/public/posters/1746972485027_Saturn%20-%20Planet.jpeg"]', ',aesthetic,', '2025-05-11 14:08:07'),
    ('NBHD - Band - Music', '90.00', 'music', '["https://jsjnmpwlnufvciptyltq.supabase.co/storage/v1/object/public/posters/1746972485062_NBHD%20-%20Band%20-%20Music.jpeg"]', ',music,', '2025-05-11 14:08:07'),
    ('Demogorgan - Strangers Things - Poster', '90.00', 'movies', '["https://jsjnmpwlnufvciptyltq.supabase.co/storage/v1/object/public/posters/1746972485045_Demogorgan%20-%20Strangers%20Things%20-%20Poster.jpeg"]', ',movies,', '2025-05-11 14:08:07'),
    ('Spider Man Miles Morales', '90.00', 'movies', '["https://jsjnmpwlnufvciptyltq.supabase.co/storage/v1/object/public/posters/1746972485056_Spider%20Man%20Miles%20Morales.jpeg"]', ',movies,', '2025-05-11 14:08:07'),
    ('Motivation - 01', '90.00', 'aesthetic', '["https://jsjnmpwlnufvciptyltq.supabase.co/storage/v1/object/public/posters/1746972485026_Motivation%20-%2001.JPG"]', ',aesthetic,', '2025-05-11 14:08:07'),
    ('Abstract Art', '90.00', 'aesthetic', '["https://jsjnmpwlnufvciptyltq.supabase.co/storage/v1/object/public/posters/1746972485047_Abstract%20Art.jpeg"]', ',aesthetic,', '2025-05-11 14:08:07'),
    ('Smith Band - Music', '90.00', 'music', '["https://jsjnmpwlnufvciptyltq.supabase.co/storage/v1/object/public/posters/1746972485065_Smith%20Band%20-%20Music.jpeg"]', ',music,', '2025-05-11 14:08:07'),
    ('Music', '90.00', 'music', '["https://jsjnmpwlnufvciptyltq.supabase.co/storage/v1/object/public/posters/1746972485062_Music.jpeg"]', ',music,', '2025-05-11 14:08:07')
  ) AS v(title, price, category, img, tags, created)
  WHERE NOT EXISTS (SELECT 1 FROM pfy.products p WHERE p.images_json = v.img);

  GET DIAGNOSTICS inserted = ROW_COUNT;
  RAISE NOTICE 'Imported % new posters for %', inserted, seller_email;
END $$;

-- STEP 2 (check): posters per category
SELECT category, count(*) FROM pfy.products WHERE deleted = FALSE GROUP BY category ORDER BY category;
