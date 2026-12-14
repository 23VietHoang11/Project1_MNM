const express = require('express');
const cors = require('cors');
const mysql = require('mysql2/promise');
const fs = require('fs');
const path = require('path');
const { URL } = require('url');
const WebSocket = require('ws');
const { WebSocketServer } = WebSocket;
require('dotenv').config();

const app = express();
const PORT = process.env.PORT || 3000;

app.use(cors());
app.use(express.json({ limit: '5mb' }));
app.use((req, res, next) => {
    console.log(`[API Log ${new Date().toLocaleTimeString()}] ${req.method} ${req.url}`);
    next();
});
app.use('/admin', express.static(path.join(__dirname, 'admin')));
app.use('/css', express.static(path.join(__dirname, 'admin', 'css')));
app.use('/js', express.static(path.join(__dirname, 'admin', 'js')));

// Cấu hình kết nối MySQL
const dbConfig = {
    host: process.env.DB_HOST || 'localhost',
    user: process.env.DB_USER || 'root',
    password: process.env.DB_PASSWORD || '',
    database: process.env.DB_NAME || 'vigil_db',
    port: process.env.DB_PORT || 3306,
    multipleStatements: true
};

let pool = null;
let useFallback = false;

let memoryDB = {
    users: [
        { id: 1, username: 'Hachimi', password: '123456', avatar: '🦊', gold: 0, gems: 0, xp: 80, level: 2, streak: 3, total_reps: 45, stage: 2, role: 'Admin', status: 1 }
    ],
    items: [],
    inventory: [{ id: 1, user_id: 1, item_id: 'helm_bronze', is_equipped: 1 }],
    friends: [],
    friend_requests: [],
    workouts: [],
    guilds: [
        { id: 1, name: 'Vigil Chiến Binh 🛡️', badge: '🛡️', slogan: 'Tập luyện bứt phá giới hạn mỗi ngày!', leader_id: 1, level: 1 }
    ],
    guild_members: [
        { id: 1, guild_id: 1, user_id: 1, role: 'LEADER' }
    ],
    guild_invitations: [],
    guild_join_requests: [],
    guild_bosses: [
        { id: 1, guild_id: 1, boss_id: 'boss_nether_dragon', boss_name: 'Hắc Long Viễn Cổ - Nidhogg', boss_title: 'SIÊU TRÙM THẾ GIỚI BANG HỘI', boss_avatar: '🐉', max_hp: 500000, current_hp: 500000, status: 'ACTIVE', reward_gold: 15000, reward_gems: 350, reward_item_id: 'weapon_dragon_slayer' }
    ],
    guild_boss_damage: []
};

// Khởi tạo Database
async function initDatabase() {
    try {
        console.log(`[MySQL] Đang thử kết nối tới MySQL ${dbConfig.host}:${dbConfig.port}...`);
        // Kết nối không chỉ định DB trước để tạo DB nếu chưa có
        const rootConn = await mysql.createConnection({
            host: dbConfig.host,
            user: dbConfig.user,
            password: dbConfig.password,
            port: dbConfig.port
        });
        await rootConn.query(`CREATE DATABASE IF NOT EXISTS \`${dbConfig.database}\` CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;`);
        await rootConn.end();

        // Tạo pool kết nối chính
        pool = mysql.createPool(dbConfig);
        console.log(`[MySQL] Đã kết nối thành công tới database '${dbConfig.database}'!`);

        // Đọc và chạy database.sql nếu bảng items chưa có
        const [tables] = await pool.query("SHOW TABLES LIKE 'items'");
        if (tables.length === 0) {
            console.log("[MySQL] Đang khởi tạo bảng và dữ liệu mẫu từ database.sql...");
            const sqlFile = path.join(__dirname, 'database.sql');
            if (fs.existsSync(sqlFile)) {
                const sqlContent = fs.readFileSync(sqlFile, 'utf8');
                await pool.query(sqlContent);
                console.log("[MySQL] Khởi tạo dữ liệu mẫu thành công!");
            }
        }
    } catch (err) {
        console.warn(`[MySQL Cảnh báo] Không thể kết nối tới MySQL (${err.message}).`);
        console.warn("[MySQL] Chuyển sang chế độ Local In-Memory Fallback để bạn có thể test ngay mà không cần bật MySQL!");
        useFallback = true;
        loadSampleMemoryItems();
    }
}

function loadSampleMemoryItems() {
    memoryDB.items = [
        // 1. MŨ GIÁP (HELMET)
        { id: 'helm_bronze', name: 'Mũ Đồng Tân Binh', slot: 'HELMET', rarity: 'COMMON', price_gold: 50, price_gems: 0, bonus_str: 0, bonus_end: 3, bonus_pre: 0, bonus_luck: 1, description: 'Mũ đồng đúc thô sơ giúp che chắn đầu khi tập nặng.', icon: '🪖' },
        { id: 'helm_scout', name: 'Nón Trinh Sát Rừng Rậm', slot: 'HELMET', rarity: 'UNCOMMON', price_gold: 90, price_gems: 0, bonus_str: 0, bonus_end: 5, bonus_pre: 2, bonus_luck: 1, description: 'Nón vải ngụy trang nhẹ nhàng cho các buổi cardio dã ngoại.', icon: '🧢' },
        { id: 'helm_iron', name: 'Thiết Giáp Đầu', slot: 'HELMET', rarity: 'RARE', price_gold: 160, price_gems: 0, bonus_str: 3, bonus_end: 7, bonus_pre: 0, bonus_luck: 2, description: 'Rèn từ sắt non tôi luyện trong nhiệt độ cao.', icon: '⛑️' },
        { id: 'helm_valkyrie', name: 'Mũ Lông Vũ Valkyrie', slot: 'HELMET', rarity: 'EPIC', price_gold: 420, price_gems: 5, bonus_str: 5, bonus_end: 14, bonus_pre: 0, bonus_luck: 8, description: 'Ban phước bởi các nữ thần chiến trận phương Bắc.', icon: '👑' },
        { id: 'helm_dragon', name: 'Vương Miện Long Thần', slot: 'HELMET', rarity: 'LEGENDARY', price_gold: 1000, price_gems: 20, bonus_str: 20, bonus_end: 18, bonus_pre: 25, bonus_luck: 12, description: 'Tỏa ra uy áp của loài rồng cổ đại, tăng cực đại thể lực.', icon: '🐉' },
        { id: 'helm_abyss', name: 'Vương Miện Vực Sâu', slot: 'HELMET', rarity: 'MYTHIC', price_gold: 2800, price_gems: 60, bonus_str: 35, bonus_end: 40, bonus_pre: 15, bonus_luck: 20, description: 'Ngưng tụ từ hắc ám vô tận dưới đáy vực, bảo hộ tuyệt đối tinh thần.', icon: '👑' },
        { id: 'helm_odin', name: 'Mũ Thần Chiến Binh Odin', slot: 'HELMET', rarity: 'ANCIENT', price_gold: 5000, price_gems: 120, bonus_str: 50, bonus_end: 55, bonus_pre: 30, bonus_luck: 35, description: 'Bảo vật của Vua các vị thần, khai mở trí tuệ và thể lực siêu phàm.', icon: '🦅' },
        { id: 'helm_divine_crown', name: 'Thần Quan Thiên Giới', slot: 'HELMET', rarity: 'DIVINE', price_gold: 8500, price_gems: 200, bonus_str: 75, bonus_end: 80, bonus_pre: 50, bonus_luck: 60, description: 'Vương miện của Đấng Tối Cao, hội tụ hào quang thái hư bảo bọc.', icon: '✨' },

        // 2. GIÁP NGỰC (ARMOR)
        { id: 'armor_leather', name: 'Áo Da Dã Ngoại', slot: 'ARMOR', rarity: 'COMMON', price_gold: 60, price_gems: 0, bonus_str: 0, bonus_end: 4, bonus_pre: 2, bonus_luck: 0, description: 'Áo da bò mềm mại, thoáng mát cho các buổi hít đất dài.', icon: '🥋' },
        { id: 'armor_chainmail', name: 'Áo Giáp Xích Bạc', slot: 'ARMOR', rarity: 'UNCOMMON', price_gold: 110, price_gems: 0, bonus_str: 2, bonus_end: 7, bonus_pre: 1, bonus_luck: 0, description: 'Kết từ hàng nghìn vòng xích thép dẻo dai phân tán lực va đập.', icon: '⛓️' },
        { id: 'armor_plate', name: 'Chiến Giáp Thép Nung', slot: 'ARMOR', rarity: 'RARE', price_gold: 180, price_gems: 0, bonus_str: 5, bonus_end: 10, bonus_pre: 0, bonus_luck: 0, description: 'Tấm giáp kiên cố bảo vệ cơ hoành và lưng dưới.', icon: '🛡️' },
        { id: 'armor_shadow', name: 'Áo Choàng Bóng Đêm', slot: 'ARMOR', rarity: 'EPIC', price_gold: 450, price_gems: 6, bonus_str: 10, bonus_end: 0, bonus_pre: 12, bonus_luck: 8, description: 'Hòa mình vào bóng tối, tăng sự tập trung và độ chuẩn xác.', icon: '🥷' },
        { id: 'armor_celestial', name: 'Thánh Giáp Quang Minh', slot: 'ARMOR', rarity: 'LEGENDARY', price_gold: 1200, price_gems: 25, bonus_str: 20, bonus_end: 28, bonus_pre: 15, bonus_luck: 0, description: 'Ánh hào quang chiếu rọi bảo bọc người chiến binh bền bỉ.', icon: '✨' },
        { id: 'armor_dragon_scale', name: 'Long Lân Thần Giáp', slot: 'ARMOR', rarity: 'MYTHIC', price_gold: 3200, price_gems: 75, bonus_str: 25, bonus_end: 60, bonus_pre: 15, bonus_luck: 20, description: 'Lớp vảy rồng kiên cố bất khả xâm phạm bảo vệ toàn thân.', icon: '🐲' },
        { id: 'armor_aegis', name: 'Thánh Giáp Bất Hoại Aegis', slot: 'ARMOR', rarity: 'ANCIENT', price_gold: 5500, price_gems: 130, bonus_str: 40, bonus_end: 80, bonus_pre: 25, bonus_luck: 35, description: 'Tấm khiên giáp huyền thoại của thần Zeus, chặn đứng mọi ngoại lực.', icon: '🛡️' },
        { id: 'armor_primordial', name: 'Hỗn Nguyên Chiến Giáp', slot: 'ARMOR', rarity: 'DIVINE', price_gold: 9500, price_gems: 240, bonus_str: 65, bonus_end: 120, bonus_pre: 45, bonus_luck: 60, description: 'Rèn từ vật chất khởi thủy trước khi vũ trụ hình thành, bất hoại vĩnh cửu.', icon: '🌌' },

        // 3. GĂNG TAY (GLOVES)
        { id: 'gloves_cloth', name: 'Băng Quấn Cổ Tay', slot: 'GLOVES', rarity: 'COMMON', price_gold: 40, price_gems: 0, bonus_str: 3, bonus_end: 0, bonus_pre: 2, bonus_luck: 0, description: 'Bảo vệ khớp cổ tay khi chống đẩy liên tục trên sàn cứng.', icon: '🥊' },
        { id: 'gloves_leather_strap', name: 'Găng Đấu Khí Thiếu Niên', slot: 'GLOVES', rarity: 'UNCOMMON', price_gold: 80, price_gems: 0, bonus_str: 5, bonus_end: 0, bonus_pre: 4, bonus_luck: 1, description: 'Găng da dê bọc khớp tăng uy lực cú đấm và chống đẩy.', icon: '🥊' },
        { id: 'gloves_grip', name: 'Găng Hít Đất Siêu Bám', slot: 'GLOVES', rarity: 'RARE', price_gold: 150, price_gems: 0, bonus_str: 8, bonus_end: 0, bonus_pre: 6, bonus_luck: 0, description: 'Đế cao su hạt kim cương chống trượt tay hoàn đối.', icon: '🧤' },
        { id: 'gloves_titan', name: 'Găng Titan Siêu Lực', slot: 'GLOVES', rarity: 'EPIC', price_gold: 400, price_gems: 5, bonus_str: 18, bonus_end: 0, bonus_pre: 8, bonus_luck: 3, description: 'Khung titan trợ lực giúp bùng nổ lực đẩy cánh tay.', icon: '🦾' },
        { id: 'gloves_infinity', name: 'Găng Tay Vô Cực', slot: 'GLOVES', rarity: 'LEGENDARY', price_gold: 1100, price_gems: 22, bonus_str: 32, bonus_end: 0, bonus_pre: 16, bonus_luck: 14, description: 'Nắm giữ sức mạnh vũ trụ gom tụ trong từng thớ cơ.', icon: '🌌' },
        { id: 'gloves_dragon_claw', name: 'Vuốt Rồng Bạt Hải', slot: 'GLOVES', rarity: 'MYTHIC', price_gold: 2600, price_gems: 55, bonus_str: 50, bonus_end: 10, bonus_pre: 30, bonus_luck: 25, description: 'Móng vuốt rồng thiêng xé toạc hư không, bùng nổ lực đẩy tay.', icon: '🐉' },
        { id: 'gloves_thunder_strike', name: 'Quyền Thủ Lôi Thần Thor', slot: 'GLOVES', rarity: 'ANCIENT', price_gold: 4800, price_gems: 110, bonus_str: 75, bonus_end: 20, bonus_pre: 40, bonus_luck: 30, description: 'Găng sắt thần thánh giúp vung sấm sét ngàn cân dễ như trở bàn tay.', icon: '⚡' },
        { id: 'gloves_creator', name: 'Thủ Ấn Khởi Nguyên', slot: 'GLOVES', rarity: 'DIVINE', price_gold: 8200, price_gems: 190, bonus_str: 110, bonus_end: 35, bonus_pre: 65, bonus_luck: 55, description: 'Bàn tay nhào nặn tinh cầu, chuyển hóa từng nhịp đẩy thành siêu sóng xung kích.', icon: '☄️' },

        // 4. GIÀY (BOOTS)
        { id: 'boots_runner', name: 'Giày Chạy Phản Lực', slot: 'BOOTS', rarity: 'COMMON', price_gold: 45, price_gems: 0, bonus_str: 0, bonus_end: 3, bonus_pre: 0, bonus_luck: 2, description: 'Êm ái, giảm chấn gối khi squat hoặc bật nhảy.', icon: '👟' },
        { id: 'boots_leather_hunter', name: 'Ủng Da Thợ Săn', slot: 'BOOTS', rarity: 'UNCOMMON', price_gold: 95, price_gems: 0, bonus_str: 1, bonus_end: 5, bonus_pre: 3, bonus_luck: 2, description: 'Bám chắc địa hình, giảm áp lực lên gót chân khi nhảy dây.', icon: '👢' },
        { id: 'boots_iron', name: 'Hộ Chân Chiến Binh', slot: 'BOOTS', rarity: 'RARE', price_gold: 150, price_gems: 0, bonus_str: 6, bonus_end: 7, bonus_pre: 0, bonus_luck: 0, description: 'Bọc thép mũi chân và ống quyển vững chãi như bàn thạch.', icon: '🥾' },
        { id: 'boots_winged', name: 'Hài Phong Thần Hermes', slot: 'BOOTS', rarity: 'EPIC', price_gold: 380, price_gems: 5, bonus_str: 0, bonus_end: 15, bonus_pre: 6, bonus_luck: 12, description: 'Đôi giày có cánh lướt đi nhẹ tựa lông hồng.', icon: '🪽' },
        { id: 'boots_abyss', name: 'Bộ Bước Vực Thẳm', slot: 'BOOTS', rarity: 'LEGENDARY', price_gold: 950, price_gems: 18, bonus_str: 18, bonus_end: 24, bonus_pre: 0, bonus_luck: 15, description: 'Mỗi bước chân để lại dư chấn khiến kẻ thù khiếp đảm.', icon: '⚡' },
        { id: 'boots_shadow_stalker', name: 'Hư Không Bộ Pháp', slot: 'BOOTS', rarity: 'MYTHIC', price_gold: 2500, price_gems: 50, bonus_str: 20, bonus_end: 35, bonus_pre: 25, bonus_luck: 30, description: 'Lướt đi giữa các chiều không gian, đôi chân không hề biết mỏi.', icon: '⚡' },
        { id: 'boots_chronos', name: 'Hài Thời Gian Chronos', slot: 'BOOTS', rarity: 'ANCIENT', price_gold: 4600, price_gems: 105, bonus_str: 30, bonus_end: 50, bonus_pre: 45, bonus_luck: 40, description: 'Bước chân thao túng thời gian, biến mỗi giây plank thành sức mạnh vô song.', icon: '⏳' },
        { id: 'boots_celestial_stride', name: 'Tiêu Dao Thần Bộ', slot: 'BOOTS', rarity: 'DIVINE', price_gold: 8000, price_gems: 180, bonus_str: 45, bonus_end: 75, bonus_pre: 70, bonus_luck: 65, description: 'Đạp mây cưỡi gió vượt qua ranh giới cõi phàm trần.', icon: '🌟' },

        // 5. BÙA CHÚ (AMULET)
        { id: 'amulet_stone', name: 'Bùa Đá May Mắn', slot: 'AMULET', rarity: 'COMMON', price_gold: 50, price_gems: 0, bonus_str: 0, bonus_end: 0, bonus_pre: 0, bonus_luck: 4, description: 'Hòn đá cuội ven suối đem lại vận may khi tập.', icon: '🪬' },
        { id: 'amulet_wolf_tooth', name: 'Nanh Sói Hoang Dã', slot: 'AMULET', rarity: 'UNCOMMON', price_gold: 100, price_gems: 0, bonus_str: 2, bonus_end: 2, bonus_pre: 2, bonus_luck: 6, description: 'Nanh sói đầu đàn mang lại giác quan nhạy bén và may mắn.', icon: '🐺' },
        { id: 'amulet_ruby', name: 'Huyết Ngọc Hồi Phục', slot: 'AMULET', rarity: 'RARE', price_gold: 190, price_gems: 0, bonus_str: 6, bonus_end: 6, bonus_pre: 0, bonus_luck: 5, description: 'Viên hồng ngọc đẩy nhanh tốc độ phục hồi cơ bắp.', icon: '🔮' },
        { id: 'amulet_eye', name: 'Mắt Ưng Tinh Anh', slot: 'AMULET', rarity: 'EPIC', price_gold: 480, price_gems: 7, bonus_str: 10, bonus_end: 0, bonus_pre: 16, bonus_luck: 10, description: 'Giúp nhìn rõ từng biên độ góc khớp chuẩn từng mi-li-mét.', icon: '👁️' },
        { id: 'amulet_sun', name: 'Thái Dương Cổ Thạch', slot: 'AMULET', rarity: 'LEGENDARY', price_gold: 1300, price_gems: 30, bonus_str: 20, bonus_end: 20, bonus_pre: 20, bonus_luck: 25, description: 'Cội nguồn sinh lực vĩnh cửu của mặt trời thiêu đốt.', icon: '☀️' },
        { id: 'amulet_boss_heart', name: 'Trái Tim Hắc Long', slot: 'AMULET', rarity: 'MYTHIC', price_gold: 4000, price_gems: 100, bonus_str: 30, bonus_end: 30, bonus_pre: 30, bonus_luck: 45, description: 'Tinh hoa sinh mệnh của Siêu Trùm Thế Giới ban phước lành.', icon: '💎' },
        { id: 'amulet_ouroboros', name: 'Ngọc Bội Vô Cực Ouroboros', slot: 'AMULET', rarity: 'ANCIENT', price_gold: 5800, price_gems: 140, bonus_str: 45, bonus_end: 45, bonus_pre: 45, bonus_luck: 60, description: 'Biểu tượng con rắn cắn đuôi luân hồi, sinh lực dồi dào bất tận.', icon: '♾️' },
        { id: 'amulet_genesis_spark', name: 'Hỏa Chủng Sáng Thế', slot: 'AMULET', rarity: 'DIVINE', price_gold: 9900, price_gems: 260, bonus_str: 70, bonus_end: 70, bonus_pre: 70, bonus_luck: 90, description: 'Tia lửa ban đầu thắp sáng muôn loài, gia tăng cực hạn mọi chỉ số.', icon: '💥' },

        // 6. VŨ KHÍ (WEAPON)
        { id: 'weapon_stick', name: 'Côn Gỗ Luyện Tập', slot: 'WEAPON', rarity: 'COMMON', price_gold: 50, price_gems: 0, bonus_str: 4, bonus_end: 0, bonus_pre: 2, bonus_luck: 0, description: 'Khúc gỗ sồi chắc nịch dùng để rèn luyện cổ tay.', icon: '🪵' },
        { id: 'weapon_dagger', name: 'Dao Găm Sát Thủ', slot: 'WEAPON', rarity: 'UNCOMMON', price_gold: 100, price_gems: 0, bonus_str: 7, bonus_end: 0, bonus_pre: 5, bonus_luck: 2, description: 'Lưỡi dao thép đen nhẹ bén, thích hợp luyện tập tốc độ cao.', icon: '🗡️' },
        { id: 'weapon_sword', name: 'Thanh Kiếm Thép Đúc', slot: 'WEAPON', rarity: 'RARE', price_gold: 180, price_gems: 0, bonus_str: 10, bonus_end: 0, bonus_pre: 6, bonus_luck: 0, description: 'Lưỡi kiếm sắc bén rèn từ lò luyện kim hoàng gia.', icon: '⚔️' },
        { id: 'weapon_axe', name: 'Rìu Chiến Berserker', slot: 'WEAPON', rarity: 'EPIC', price_gold: 460, price_gems: 6, bonus_str: 22, bonus_end: 8, bonus_pre: 0, bonus_luck: 0, description: 'Chiếc rìu khổng lồ dành riêng cho những chiến binh cuồng nộ.', icon: '🪓' },
        { id: 'weapon_excalibur', name: 'Thánh Kiếm Excalibur', slot: 'WEAPON', rarity: 'LEGENDARY', price_gold: 1400, price_gems: 30, bonus_str: 35, bonus_end: 0, bonus_pre: 18, bonus_luck: 15, description: 'Bảo kiếm huyền thoại cắm sâu trong đá.', icon: '🗡️' },
        { id: 'weapon_dragon_slayer', name: 'Đại Đao Trảm Long', slot: 'WEAPON', rarity: 'MYTHIC', price_gold: 3500, price_gems: 80, bonus_str: 65, bonus_end: 15, bonus_pre: 35, bonus_luck: 25, description: 'Thần binh rèn từ vảy và răng Hắc Long, uy lực hủy thiên diệt địa.', icon: '🗡️' },
        { id: 'weapon_gungnir', name: 'Thần Thương Gungnir', slot: 'WEAPON', rarity: 'ANCIENT', price_gold: 6000, price_gems: 150, bonus_str: 85, bonus_end: 25, bonus_pre: 60, bonus_luck: 40, description: 'Ngọn thương thần thoại bách phát bách trúng, uy lực xuyên thủng mọi hàng phòng thủ.', icon: '🔱' },
        { id: 'weapon_god_slayer', name: 'Đồ Thần Cực Kiếm', slot: 'WEAPON', rarity: 'DIVINE', price_gold: 10000, price_gems: 300, bonus_str: 130, bonus_end: 40, bonus_pre: 80, bonus_luck: 70, description: 'Thần binh chí tôn trảm phá thần ma, đòn đánh xé rách thực tại.', icon: '⚔️' }
    ];
}

// ====================== CÁC ENDPOINT REST API ======================

// 1. Kiểm tra trạng thái máy chủ
app.get('/api/health', (req, res) => {
    res.json({
        status: 'ok',
        mode: useFallback ? 'in-memory-fallback' : 'mysql',
        database: dbConfig.database,
        time: new Date().toISOString()
    });
});

// =========================================================================
// 1. XÁC THỰC: ĐĂNG KÝ & ĐĂNG NHẬP
// =========================================================================

// A. ĐĂNG KÝ TÀI KHOẢN MỚI
app.post('/api/auth/register', async (req, res) => {
    const { username, password, avatar } = req.body;
    if (!username || !password) {
        return res.status(400).json({ success: false, error: 'Vui lòng nhập tên tài khoản và mật khẩu!' });
    }
    const chosenAvatar = avatar || '🧑‍🎤';

    try {
        if (!useFallback) {
            const [existing] = await pool.query('SELECT id FROM users WHERE username = ?', [username]);
            if (existing.length > 0) {
                return res.status(400).json({ success: false, error: 'Tên tài khoản đã tồn tại, vui lòng chọn tên khác!' });
            }

            const [result] = await pool.query(`
                INSERT INTO users (username, password, avatar, gold, gems, xp, level, streak, total_reps, stage)
                VALUES (?, ?, ?, 0, 0, 0, 1, 1, 0, 1)
            `, [username, password, chosenAvatar]);

            const newUserId = result.insertId;
            // Tặng mũ đồng cơ bản
            await pool.query('INSERT INTO user_inventory (user_id, item_id, is_equipped) VALUES (?, "helm_bronze", TRUE)', [newUserId]);

            const [users] = await pool.query('SELECT id, username, avatar, gold, gems, xp, level, streak, total_reps, stage FROM users WHERE id = ?', [newUserId]);
            return res.json({ success: true, message: 'Đăng ký thành công!', user: users[0] });
        } else {
            const exists = memoryDB.users.some(u => u.username.toLowerCase() === username.toLowerCase());
            if (exists) {
                return res.status(400).json({ success: false, error: 'Tên tài khoản đã tồn tại, vui lòng chọn tên khác!' });
            }
            const newUser = {
                id: memoryDB.users.length + 1,
                username,
                password,
                avatar: chosenAvatar,
                gold: 0,
                gems: 0,
                xp: 0,
                level: 1,
                streak: 1,
                total_reps: 0,
                stage: 1
            };
            memoryDB.users.push(newUser);
            memoryDB.inventory.push({ id: memoryDB.inventory.length + 1, user_id: newUser.id, item_id: 'helm_bronze', is_equipped: 1 });
            return res.json({ success: true, message: 'Đăng ký thành công!', user: newUser });
        }
    } catch (err) {
        res.status(500).json({ success: false, error: err.message });
    }
});

// B. ĐĂNG NHẬP
app.post('/api/auth/login', async (req, res) => {
    const { username, password } = req.body;
    if (!username || !password) {
        return res.status(400).json({ success: false, error: 'Vui lòng nhập tên tài khoản và mật khẩu!' });
    }

    try {
        if (!useFallback) {
            const [users] = await pool.query('SELECT * FROM users WHERE username = ?', [username]);
            if (users.length === 0) {
                return res.status(404).json({ success: false, error: 'Tài khoản không tồn tại!' });
            }
            const user = users[0];
            if (user.password && user.password !== password) {
                return res.status(401).json({ success: false, error: 'Mật khẩu không chính xác!' });
            }
            return res.json({
                success: true,
                message: 'Đăng nhập thành công!',
                user: {
                    id: user.id,
                    username: user.username,
                    avatar: user.avatar || '🧑‍🎤',
                    gold: user.gold,
                    gems: user.gems,
                    xp: user.xp,
                    level: user.level,
                    streak: user.streak,
                    total_reps: user.total_reps,
                    stage: user.stage
                }
            });
        } else {
            const user = memoryDB.users.find(u => u.username.toLowerCase() === username.toLowerCase());
            if (!user) {
                return res.status(404).json({ success: false, error: 'Tài khoản không tồn tại!' });
            }
            if (user.password && user.password !== password) {
                return res.status(401).json({ success: false, error: 'Mật khẩu không chính xác!' });
            }
            return res.json({ success: true, message: 'Đăng nhập thành công!', user });
        }
    } catch (err) {
        res.status(500).json({ success: false, error: err.message });
    }
});

// 2. Lấy thông tin người chơi, chỉ số, và kho đồ
app.get('/api/user/:username', async (req, res) => {
    const { username } = req.params;
    try {
        if (!useFallback) {
            let [users] = await pool.query('SELECT * FROM users WHERE username = ?', [username]);
            if (users.length === 0) {
                await pool.query('INSERT INTO users (username) VALUES (?)', [username]);
                [users] = await pool.query('SELECT * FROM users WHERE username = ?', [username]);
            }
            const user = users[0];

            // Lấy kho đồ và trang bị hiện tại
            const [inventory] = await pool.query(`
                SELECT ui.id as inv_id, ui.is_equipped, i.* 
                FROM user_inventory ui
                JOIN items i ON ui.item_id = i.id
                WHERE ui.user_id = ?
            `, [user.id]);

            return res.json({ user, inventory });
        } else {
            let user = memoryDB.users.find(u => u.username === username);
            if (!user) {
                user = { id: memoryDB.users.length + 1, username, gold: 0, gems: 0, xp: 0, level: 1, streak: 0, total_reps: 0, stage: 1 };
                memoryDB.users.push(user);
            }
            const inventory = memoryDB.inventory
                .filter(inv => inv.user_id === user.id)
                .map(inv => {
                    const item = memoryDB.items.find(i => i.id === inv.item_id);
                    return { inv_id: inv.id, is_equipped: inv.is_equipped, ...item };
                });
            return res.json({ user, inventory });
        }
    } catch (err) {
        res.status(500).json({ error: err.message });
    }
});

// 3. Lấy danh sách vật phẩm trong Cửa Hàng
app.get('/api/shop/items', async (req, res) => {
    try {
        if (!useFallback) {
            const [items] = await pool.query('SELECT * FROM items ORDER BY price_gold ASC');
            return res.json(items);
        } else {
            return res.json(memoryDB.items);
        }
    } catch (err) {
        res.status(500).json({ error: err.message });
    }
});

// 4. Mua vật phẩm từ Cửa Hàng
app.post('/api/shop/buy', async (req, res) => {
    const { username, itemId } = req.body;
    try {
        if (!useFallback) {
            const [users] = await pool.query('SELECT * FROM users WHERE username = ?', [username]);
            const [items] = await pool.query('SELECT * FROM items WHERE id = ?', [itemId]);
            if (users.length === 0 || items.length === 0) return res.status(404).json({ error: 'Không tìm thấy người dùng hoặc vật phẩm' });

            const user = users[0];
            const item = items[0];

            if (user.gold < item.price_gold || user.gems < item.price_gems) {
                return res.status(400).json({ error: 'Không đủ Vàng hoặc Kim Cương để mua vật phẩm này!' });
            }

            // Trừ tiền và thêm vào kho đồ
            await pool.query('UPDATE users SET gold = gold - ?, gems = gems - ? WHERE id = ?', [item.price_gold, item.price_gems, user.id]);
            await pool.query('INSERT INTO user_inventory (user_id, item_id, is_equipped) VALUES (?, ?, FALSE)', [user.id, item.id]);

            return res.json({ success: true, message: `Mua thành công ${item.name}!`, item });
        } else {
            const user = memoryDB.users.find(u => u.username === username);
            const item = memoryDB.items.find(i => i.id === itemId);
            if (!user || !item) return res.status(404).json({ error: 'Không tìm thấy' });

            if (user.gold < item.price_gold || user.gems < item.price_gems) {
                return res.status(400).json({ error: 'Không đủ Vàng hoặc Kim Cương!' });
            }
            user.gold -= item.price_gold;
            user.gems -= item.price_gems;
            memoryDB.inventory.push({ id: memoryDB.inventory.length + 1, user_id: user.id, item_id: item.id, is_equipped: 0 });
            return res.json({ success: true, message: `Mua thành công ${item.name}!`, item });
        }
    } catch (err) {
        res.status(500).json({ error: err.message });
    }
});

// 5. Trang bị vật phẩm vào slot của Anh Hùng
app.post('/api/inventory/equip', async (req, res) => {
    const { username, invId } = req.body;
    try {
        if (!useFallback) {
            const [users] = await pool.query('SELECT * FROM users WHERE username = ?', [username]);
            if (users.length === 0) return res.status(404).json({ error: 'User không tồn tại' });
            const user = users[0];

            const [invEntries] = await pool.query(`
                SELECT ui.*, i.slot 
                FROM user_inventory ui
                JOIN items i ON ui.item_id = i.id
                WHERE ui.id = ? AND ui.user_id = ?
            `, [invId, user.id]);
            if (invEntries.length === 0) return res.status(404).json({ error: 'Không tìm thấy vật phẩm trong kho' });

            const targetSlot = invEntries[0].slot;

            // Tháo tất cả các món đồ cùng loại slot đang đeo
            await pool.query(`
                UPDATE user_inventory ui
                JOIN items i ON ui.item_id = i.id
                SET ui.is_equipped = FALSE
                WHERE ui.user_id = ? AND i.slot = ?
            `, [user.id, targetSlot]);

            // Trang bị món đồ mới
            await pool.query('UPDATE user_inventory SET is_equipped = TRUE WHERE id = ?', [invId]);
            return res.json({ success: true, message: 'Đã trang bị thành công!' });
        } else {
            const user = memoryDB.users.find(u => u.username === username);
            const inv = memoryDB.inventory.find(i => i.id === invId && i.user_id === user.id);
            if (!inv) return res.status(404).json({ error: 'Không tìm thấy' });
            const item = memoryDB.items.find(i => i.id === inv.item_id);

            // Tháo món cùng slot
            memoryDB.inventory.forEach(otherInv => {
                const otherItem = memoryDB.items.find(i => i.id === otherInv.item_id);
                if (otherItem && otherItem.slot === item.slot && otherInv.user_id === user.id) {
                    otherInv.is_equipped = 0;
                }
            });
            inv.is_equipped = 1;
            return res.json({ success: true, message: 'Đã trang bị thành công!' });
        }
    } catch (err) {
        res.status(500).json({ error: err.message });
    }
});

// 6. Tháo trang bị
app.post('/api/inventory/unequip', async (req, res) => {
    const { username, invId } = req.body;
    try {
        if (!useFallback) {
            await pool.query('UPDATE user_inventory SET is_equipped = FALSE WHERE id = ?', [invId]);
            return res.json({ success: true, message: 'Đã tháo trang bị!' });
        } else {
            const inv = memoryDB.inventory.find(i => i.id === invId);
            if (inv) inv.is_equipped = 0;
            return res.json({ success: true, message: 'Đã tháo trang bị!' });
        }
    } catch (err) {
        res.status(500).json({ error: err.message });
    }
});

// 7. Hoàn thành bài tập & Tính toán Tỷ Lệ Rớt Đồ (Loot Drop Rate System)
app.post('/api/workout/finish', async (req, res) => {
    const { username, exercise, reps, holdSeconds, score, isBoss, isFreeTraining } = req.body;
    if (!score || score <= 0) return res.status(400).json({ error: 'Score phải lớn hơn 0' });

    try {
        let user;
        let allItems = [];

        if (!useFallback) {
            const [users] = await pool.query('SELECT * FROM users WHERE username = ?', [username]);
            user = users[0];
            const [items] = await pool.query('SELECT * FROM items');
            allItems = items;
        } else {
            user = memoryDB.users.find(u => u.username === username);
            allItems = memoryDB.items;
        }

        const todayStr = new Date().toISOString().split('T')[0];
        let newStreak = user.streak;
        if (user.last_workout_date !== todayStr) {
            const yesterday = new Date();
            yesterday.setDate(yesterday.getDate() - 1);
            const yesterdayStr = yesterday.toISOString().split('T')[0];
            newStreak = (user.last_workout_date === yesterdayStr) ? user.streak + 1 : 1;
        }
        const newTotalReps = user.total_reps + score;

        let droppedItem = null;
        let xpEarned = 0;
        let goldEarned = 0;
        let newXp = user.xp;
        let newLevel = user.level;
        let newGold = user.gold;
        let newStage = user.stage;

        if (isFreeTraining) {
            // Chế độ tập tự do: không có thưởng, không rơi đồ, không tăng stage
            xpEarned = 0;
            goldEarned = 0;
            droppedItem = null;
        } else {
            // 1. Tính toán thuộc tính tổng (Base + bonus từ trang bị đang đeo)
            let totalLuck = 5 + Math.floor(user.total_reps / 5);
            if (!useFallback) {
                const [bonus] = await pool.query(`
                    SELECT SUM(i.bonus_luck) as sum_luck 
                    FROM user_inventory ui
                    JOIN items i ON ui.item_id = i.id
                    WHERE ui.user_id = ? AND ui.is_equipped = TRUE
                `, [user.id]);
                if (bonus[0].sum_luck) totalLuck += Number(bonus[0].sum_luck);
            }

            // 2. TÍNH TỶ LỆ RỚT ĐỒ (Đã giảm theo cân bằng game):
            // Quái thường: Base 12% + (Luck * 0.2%) (Tối đa 25%)
            // Trùm: Base 35% + (Luck * 0.3%) (Tối đa 50%)
            const baseRate = isBoss ? 0.35 : 0.12;
            const luckBonus = isBoss ? totalLuck * 0.003 : totalLuck * 0.002;
            const maxChance = isBoss ? 0.50 : 0.25;
            const dropChance = Math.min(maxChance, baseRate + luckBonus);
            const rollDrop = Math.random();

            if (rollDrop <= dropChance) {
                const rollRarity = Math.random();
                let chosenRarity = 'COMMON';
                if (isBoss) {
                    const luckFactor = totalLuck * 0.001;
                    if (rollRarity < 0.01 + luckFactor * 0.1) chosenRarity = 'DIVINE';
                    else if (rollRarity < 0.04 + luckFactor * 0.2) chosenRarity = 'ANCIENT';
                    else if (rollRarity < 0.10 + luckFactor * 0.3) chosenRarity = 'MYTHIC';
                    else if (rollRarity < 0.22 + luckFactor * 0.4) chosenRarity = 'LEGENDARY';
                    else if (rollRarity < 0.45) chosenRarity = 'EPIC';
                    else if (rollRarity < 0.75) chosenRarity = 'RARE';
                    else chosenRarity = 'UNCOMMON';
                } else {
                    const luckFactor = totalLuck * 0.0005;
                    if (rollRarity < 0.002 + luckFactor * 0.05) chosenRarity = 'MYTHIC';
                    else if (rollRarity < 0.015 + luckFactor * 0.1) chosenRarity = 'LEGENDARY';
                    else if (rollRarity < 0.08 + luckFactor * 0.2) chosenRarity = 'EPIC';
                    else if (rollRarity < 0.25) chosenRarity = 'RARE';
                    else if (rollRarity < 0.60) chosenRarity = 'UNCOMMON';
                    else chosenRarity = 'COMMON';
                }

                const candidateItems = allItems.filter(i => i.rarity === chosenRarity);
                if (candidateItems.length > 0) {
                    droppedItem = candidateItems[Math.floor(Math.random() * candidateItems.length)];
                } else {
                    droppedItem = allItems[Math.floor(Math.random() * allItems.length)];
                }
            }

            // 3. Tính toán phần thưởng kinh nghiệm, vàng
            xpEarned = isBoss ? score * 15 : score * 8;
            goldEarned = isBoss ? score * 4 : score * 2;
            newGold += goldEarned;
            newXp += xpEarned;

            let xpNeeded = 80 + newLevel * 160;
            while (newXp >= xpNeeded) {
                newXp -= xpNeeded;
                newLevel++;
                xpNeeded = 80 + newLevel * 160;
            }
        }

        // Lưu vào cơ sở dữ liệu
        if (!useFallback) {
            await pool.query(`
                UPDATE users 
                SET gold = ?, xp = ?, level = ?, streak = ?, total_reps = ?, stage = ?, last_workout_date = ?
                WHERE id = ?
            `, [newGold, newXp, newLevel, newStreak, newTotalReps, newStage, todayStr, user.id]);

            let droppedItemId = null;
            if (droppedItem) {
                droppedItemId = droppedItem.id;
                await pool.query('INSERT INTO user_inventory (user_id, item_id, is_equipped) VALUES (?, ?, FALSE)', [user.id, droppedItem.id]);
            }

            await pool.query(`
                INSERT INTO workouts (user_id, exercise, reps, hold_seconds, score, xp_earned, gold_earned, dropped_item_id)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?)
            `, [user.id, exercise, reps || 0, holdSeconds || 0, score, xpEarned, goldEarned, droppedItemId]);
        } else {
            user.gold = newGold;
            user.xp = newXp;
            user.level = newLevel;
            user.streak = newStreak;
            user.total_reps = newTotalReps;
            user.stage = newStage;
            user.last_workout_date = todayStr;
            if (droppedItem) {
                memoryDB.inventory.push({ id: memoryDB.inventory.length + 1, user_id: user.id, item_id: droppedItem.id, is_equipped: 0 });
            }
        }

        return res.json({
            success: true,
            score,
            xpEarned,
            goldEarned,
            newLevel,
            newGold,
            newXp,
            newStreak,
            droppedItem // Trả về vật phẩm vừa rớt (nếu có)
        });
    } catch (err) {
        res.status(500).json({ error: err.message });
    }
});

// =========================================================================
// 8. BẠN BÈ & BẢNG XẾP HẠNG THẾ GIỚI
// =========================================================================

// A. THÊM BẠN BÈ BẰNG TÊN TÀI KHOẢN
app.post('/api/friends/add', async (req, res) => {
    const { username, friendUsername } = req.body;
    if (!username || !friendUsername) return res.status(400).json({ success: false, error: 'Thiếu thông tin người chơi!' });
    if (username.toLowerCase() === friendUsername.toLowerCase()) {
        return res.status(400).json({ success: false, error: 'Không thể kết bạn với chính mình!' });
    }

    try {
        if (!useFallback) {
            const [users] = await pool.query('SELECT id FROM users WHERE username = ?', [username]);
            const [friends] = await pool.query('SELECT id FROM users WHERE username = ?', [friendUsername]);
            if (users.length === 0 || friends.length === 0) {
                return res.status(404).json({ success: false, error: 'Không tìm thấy người chơi "' + friendUsername + '"!' });
            }
            const userId = users[0].id;
            const friendId = friends[0].id;

            // Kiểm tra đã là bạn chưa
            const [existing] = await pool.query('SELECT id FROM friends WHERE user_id = ? AND friend_id = ?', [userId, friendId]);
            if (existing.length > 0) {
                return res.status(400).json({ success: false, error: 'Hai bạn đã là bạn bè từ trước!' });
            }

            // Kết bạn hai chiều
            await pool.query('INSERT IGNORE INTO friends (user_id, friend_id) VALUES (?, ?), (?, ?)', [userId, friendId, friendId, userId]);
            return res.json({ success: true, message: 'Đã kết bạn thành công với ' + friendUsername + '!' });
        } else {
            const user = memoryDB.users.find(u => u.username.toLowerCase() === username.toLowerCase());
            const friend = memoryDB.users.find(u => u.username.toLowerCase() === friendUsername.toLowerCase());
            if (!user || !friend) return res.status(404).json({ success: false, error: 'Không tìm thấy người chơi "' + friendUsername + '"!' });

            if (!memoryDB.friends) memoryDB.friends = [];
            const alreadyFriend = memoryDB.friends.some(f => f.user_id === user.id && f.friend_id === friend.id);
            if (alreadyFriend) return res.status(400).json({ success: false, error: 'Hai bạn đã là bạn bè từ trước!' });

            memoryDB.friends.push({ id: memoryDB.friends.length + 1, user_id: user.id, friend_id: friend.id });
            memoryDB.friends.push({ id: memoryDB.friends.length + 1, user_id: friend.id, friend_id: user.id });
            return res.json({ success: true, message: 'Đã kết bạn thành công với ' + friendUsername + '!' });
        }
    } catch (err) {
        res.status(500).json({ success: false, error: err.message });
    }
});

// B. LẤY DANH SÁCH BẠN BÈ
app.get('/api/friends/:username', async (req, res) => {
    const { username } = req.params;
    try {
        if (!useFallback) {
            const [users] = await pool.query('SELECT id FROM users WHERE username = ?', [username]);
            if (users.length === 0) return res.status(404).json({ error: 'Không tìm thấy người chơi' });
            const userId = users[0].id;

            const [rows] = await pool.query(`
                SELECT u.id, u.username, u.avatar, u.level, u.streak, u.total_reps,
                    (50 + u.total_reps * 25 + u.level * 30) AS combat_power
                FROM friends f
                JOIN users u ON f.friend_id = u.id
                WHERE f.user_id = ?
                ORDER BY combat_power DESC
            `, [userId]);
            return res.json({ success: true, friends: rows });
        } else {
            const user = memoryDB.users.find(u => u.username.toLowerCase() === username.toLowerCase());
            if (!user) return res.status(404).json({ error: 'Không tìm thấy người chơi' });
            if (!memoryDB.friends) memoryDB.friends = [];

            const friendIds = memoryDB.friends.filter(f => f.user_id === user.id).map(f => f.friend_id);
            const friends = memoryDB.users
                .filter(u => friendIds.includes(u.id))
                .map(u => ({
                    id: u.id,
                    username: u.username,
                    avatar: u.avatar || '🧑‍🎤',
                    level: u.level,
                    streak: u.streak,
                    total_reps: u.total_reps,
                    combat_power: 50 + u.total_reps * 25 + u.level * 30
                }));
            return res.json({ success: true, friends });
        }
    } catch (err) {
        res.status(500).json({ error: err.message });
    }
});

// C. HỦY KẾT BẠN
app.post('/api/friends/remove', async (req, res) => {
    const { username, friendUsername } = req.body;
    try {
        if (!useFallback) {
            const [users] = await pool.query('SELECT id FROM users WHERE username = ?', [username]);
            const [friends] = await pool.query('SELECT id FROM users WHERE username = ?', [friendUsername]);
            if (users.length === 0 || friends.length === 0) return res.status(404).json({ error: 'Không tìm thấy người chơi' });

            await pool.query('DELETE FROM friends WHERE (user_id = ? AND friend_id = ?) OR (user_id = ? AND friend_id = ?)', 
                [users[0].id, friends[0].id, friends[0].id, users[0].id]);
            return res.json({ success: true, message: 'Đã hủy kết bạn!' });
        } else {
            const user = memoryDB.users.find(u => u.username.toLowerCase() === username.toLowerCase());
            const friend = memoryDB.users.find(u => u.username.toLowerCase() === friendUsername.toLowerCase());
            if (!user || !friend) return res.status(404).json({ error: 'Không tìm thấy người chơi' });

            if (memoryDB.friends) {
                memoryDB.friends = memoryDB.friends.filter(f => !( (f.user_id === user.id && f.friend_id === friend.id) || (f.user_id === friend.id && f.friend_id === user.id) ));
            }
            return res.json({ success: true, message: 'Đã hủy kết bạn!' });
        }
    } catch (err) {
        res.status(500).json({ error: err.message });
    }
});

// D. GỬI LỜI MỜI KẾT BẠN
app.post('/api/friends/request', async (req, res) => {
    const { username, targetUsername } = req.body;
    if (!username || !targetUsername) return res.status(400).json({ error: 'Thiếu thông tin người chơi!' });
    if (username.toLowerCase() === targetUsername.toLowerCase()) return res.status(400).json({ error: 'Không thể kết bạn với chính mình!' });

    try {
        if (!useFallback) {
            const [senders] = await pool.query('SELECT id FROM users WHERE username = ?', [username]);
            const [receivers] = await pool.query('SELECT id FROM users WHERE username = ?', [targetUsername]);
            if (senders.length === 0 || receivers.length === 0) return res.status(404).json({ error: 'Không tìm thấy người chơi!' });
            const sId = senders[0].id;
            const rId = receivers[0].id;

            const [friends] = await pool.query('SELECT id FROM friends WHERE user_id = ? AND friend_id = ?', [sId, rId]);
            if (friends.length > 0) return res.status(400).json({ error: 'Hai bạn đã là bạn bè!' });

            await pool.query('INSERT INTO friend_requests (sender_id, receiver_id, status) VALUES (?, ?, "PENDING") ON DUPLICATE KEY UPDATE status="PENDING"', [sId, rId]);
            return res.json({ success: true, message: `Đã gửi lời mời kết bạn tới ${targetUsername}!` });
        } else {
            if (!memoryDB.friend_requests) memoryDB.friend_requests = [];
            const sender = memoryDB.users.find(u => u.username.toLowerCase() === username.toLowerCase());
            const receiver = memoryDB.users.find(u => u.username.toLowerCase() === targetUsername.toLowerCase());
            if (!sender || !receiver) return res.status(404).json({ error: 'Không tìm thấy người chơi!' });

            memoryDB.friend_requests.push({ id: memoryDB.friend_requests.length + 1, sender_id: sender.id, receiver_id: receiver.id, status: 'PENDING' });
            return res.json({ success: true, message: `Đã gửi lời mời kết bạn tới ${targetUsername}!` });
        }
    } catch (err) {
        res.status(500).json({ error: err.message });
    }
});

// E. PHẢN HỒI LỜI MỜI KẾT BẠN (CHẤP NHẬN HOẶC TỪ CHỐI)
app.post('/api/friends/respond', async (req, res) => {
    const { username, requestId, action } = req.body; // action: 'ACCEPT' or 'DECLINE'
    try {
        if (!useFallback) {
            const [reqs] = await pool.query('SELECT fr.*, u.username as sender_name FROM friend_requests fr JOIN users u ON fr.sender_id = u.id WHERE fr.id = ?', [requestId]);
            if (reqs.length === 0) return res.status(404).json({ error: 'Không tìm thấy lời mời!' });
            const fr = reqs[0];

            if (action === 'ACCEPT') {
                await pool.query('INSERT IGNORE INTO friends (user_id, friend_id) VALUES (?, ?), (?, ?)', [fr.sender_id, fr.receiver_id, fr.receiver_id, fr.sender_id]);
                await pool.query('DELETE FROM friend_requests WHERE id = ?', [requestId]);
                return res.json({ success: true, message: `Đã chấp nhận lời mời kết bạn từ ${fr.sender_name}!` });
            } else {
                await pool.query('DELETE FROM friend_requests WHERE id = ?', [requestId]);
                return res.json({ success: true, message: 'Đã từ chối lời mời kết bạn.' });
            }
        } else {
            if (!memoryDB.friend_requests) memoryDB.friend_requests = [];
            const idx = memoryDB.friend_requests.findIndex(r => r.id === requestId);
            if (idx === -1) return res.status(404).json({ error: 'Không tìm thấy lời mời!' });
            const fr = memoryDB.friend_requests[idx];

            if (action === 'ACCEPT') {
                if (!memoryDB.friends) memoryDB.friends = [];
                memoryDB.friends.push({ id: memoryDB.friends.length + 1, user_id: fr.sender_id, friend_id: fr.receiver_id });
                memoryDB.friends.push({ id: memoryDB.friends.length + 1, user_id: fr.receiver_id, friend_id: fr.sender_id });
                memoryDB.friend_requests.splice(idx, 1);
                return res.json({ success: true, message: 'Đã chấp nhận lời mời kết bạn!' });
            } else {
                memoryDB.friend_requests.splice(idx, 1);
                return res.json({ success: true, message: 'Đã từ chối lời mời kết bạn.' });
            }
        }
    } catch (err) {
        res.status(500).json({ error: err.message });
    }
});

// F. GỬI LỜI MỜI GIA NHẬP BANG HỘI
app.post('/api/guilds/invite', async (req, res) => {
    const { inviterUsername, targetUsername, guildId } = req.body;
    try {
        if (!useFallback) {
            const [inviters] = await pool.query('SELECT id FROM users WHERE username = ?', [inviterUsername]);
            const [targets] = await pool.query('SELECT id FROM users WHERE username = ?', [targetUsername]);
            if (inviters.length === 0 || targets.length === 0) return res.status(404).json({ error: 'Không tìm thấy người chơi!' });

            await pool.query('INSERT INTO guild_invitations (guild_id, inviter_id, invitee_id, status) VALUES (?, ?, ?, "PENDING")', 
                [guildId, inviters[0].id, targets[0].id]);
            return res.json({ success: true, message: `Đã gửi lời mời gia nhập bang tới ${targetUsername}!` });
        } else {
            if (!memoryDB.guild_invitations) memoryDB.guild_invitations = [];
            const inviter = memoryDB.users.find(u => u.username.toLowerCase() === inviterUsername.toLowerCase());
            const target = memoryDB.users.find(u => u.username.toLowerCase() === targetUsername.toLowerCase());
            if (!inviter || !target) return res.status(404).json({ error: 'Không tìm thấy người chơi!' });

            memoryDB.guild_invitations.push({ id: memoryDB.guild_invitations.length + 1, guild_id: guildId, inviter_id: inviter.id, invitee_id: target.id, status: 'PENDING' });
            return res.json({ success: true, message: `Đã gửi lời mời gia nhập bang tới ${targetUsername}!` });
        }
    } catch (err) {
        res.status(500).json({ error: err.message });
    }
});

// G1. NỘP ĐƠN XIN GIA NHẬP BANG HỘI (Cần Chủ Bang Phê Duyệt)
app.post('/api/guilds/apply', async (req, res) => {
    const { username, guildId } = req.body;
    try {
        if (!useFallback) {
            const [users] = await pool.query('SELECT id FROM users WHERE username = ?', [username]);
            if (users.length === 0) return res.status(404).json({ error: 'Không tìm thấy người chơi!' });
            const userId = users[0].id;

            const [members] = await pool.query('SELECT id FROM guild_members WHERE user_id = ?', [userId]);
            if (members.length > 0) return res.status(400).json({ error: 'Bạn đang là thành viên của bang hội khác!' });

            const [existing] = await pool.query('SELECT id, status FROM guild_join_requests WHERE guild_id = ? AND user_id = ?', [guildId, userId]);
            if (existing.length > 0 && existing[0].status === 'PENDING') {
                return res.status(400).json({ error: 'Đơn xin gia nhập của bạn đang chờ chủ bang phê duyệt!' });
            }

            await pool.query(
                'INSERT INTO guild_join_requests (guild_id, user_id, status) VALUES (?, ?, "PENDING") ON DUPLICATE KEY UPDATE status="PENDING", created_at=CURRENT_TIMESTAMP',
                [guildId, userId]
            );
            return res.json({ success: true, message: 'Đã gửi đơn xin gia nhập! Đang chờ Chủ bang phê duyệt.' });
        } else {
            if (!memoryDB.guild_join_requests) memoryDB.guild_join_requests = [];
            const user = memoryDB.users.find(u => u.username.toLowerCase() === username.toLowerCase());
            if (!user) return res.status(404).json({ error: 'Không tìm thấy người chơi!' });

            const isMember = memoryDB.guild_members.some(m => m.user_id === user.id);
            if (isMember) return res.status(400).json({ error: 'Bạn đang là thành viên của bang hội khác!' });

            const pending = memoryDB.guild_join_requests.find(r => r.guild_id == guildId && r.user_id === user.id && r.status === 'PENDING');
            if (pending) return res.status(400).json({ error: 'Đơn xin gia nhập của bạn đang chờ chủ bang phê duyệt!' });

            memoryDB.guild_join_requests.push({
                id: memoryDB.guild_join_requests.length + 1,
                guild_id: parseInt(guildId),
                user_id: user.id,
                status: 'PENDING',
                created_at: new Date().toISOString()
            });
            return res.json({ success: true, message: 'Đã gửi đơn xin gia nhập! Đang chờ Chủ bang phê duyệt.' });
        }
    } catch (err) {
        res.status(500).json({ error: err.message });
    }
});

// G2. HỦY ĐƠN XIN GIA NHẬP BANG HỘI
app.post('/api/guilds/cancel-application', async (req, res) => {
    const { username, guildId, applicationId } = req.body;
    try {
        if (!useFallback) {
            const [users] = await pool.query('SELECT id FROM users WHERE username = ?', [username]);
            if (users.length === 0) return res.status(404).json({ error: 'Không tìm thấy người chơi!' });
            const userId = users[0].id;

            if (applicationId) {
                await pool.query('DELETE FROM guild_join_requests WHERE id = ? AND user_id = ?', [applicationId, userId]);
            } else if (guildId) {
                await pool.query('DELETE FROM guild_join_requests WHERE guild_id = ? AND user_id = ?', [guildId, userId]);
            }
            return res.json({ success: true, message: 'Đã hủy đơn xin gia nhập bang hội.' });
        } else {
            if (!memoryDB.guild_join_requests) memoryDB.guild_join_requests = [];
            const user = memoryDB.users.find(u => u.username.toLowerCase() === username.toLowerCase());
            if (!user) return res.status(404).json({ error: 'Không tìm thấy người chơi!' });

            memoryDB.guild_join_requests = memoryDB.guild_join_requests.filter(r => {
                if (applicationId && r.id === parseInt(applicationId) && r.user_id === user.id) return false;
                if (guildId && r.guild_id === parseInt(guildId) && r.user_id === user.id) return false;
                return true;
            });
            return res.json({ success: true, message: 'Đã hủy đơn xin gia nhập bang hội.' });
        }
    } catch (err) {
        res.status(500).json({ error: err.message });
    }
});

// G3. LẤY DANH SÁCH ĐƠN XIN GIA NHẬP CHỜ PHÊ DUYỆT (Dành cho Chủ Bang)
app.get('/api/guilds/applications/:guildId', async (req, res) => {
    const guildId = parseInt(req.params.guildId);
    try {
        if (!useFallback) {
            const [rows] = await pool.query(`
                SELECT r.id, r.guild_id, r.user_id, r.status, r.created_at,
                       u.username, u.avatar, u.level, u.total_reps, g.name as guild_name
                FROM guild_join_requests r
                JOIN users u ON r.user_id = u.id
                JOIN guilds g ON r.guild_id = g.id
                WHERE r.guild_id = ? AND r.status = 'PENDING'
                ORDER BY r.id DESC
            `, [guildId]);
            return res.json({ success: true, applications: rows });
        } else {
            if (!memoryDB.guild_join_requests) memoryDB.guild_join_requests = [];
            const pendingReqs = memoryDB.guild_join_requests.filter(r => r.guild_id === guildId && r.status === 'PENDING');
            const applications = pendingReqs.map(r => {
                const u = memoryDB.users.find(user => user.id === r.user_id) || {};
                const g = memoryDB.guilds.find(guild => guild.id === r.guild_id) || {};
                return {
                    id: r.id,
                    guild_id: r.guild_id,
                    user_id: r.user_id,
                    status: r.status,
                    created_at: r.created_at,
                    username: u.username || 'Chiến Binh',
                    avatar: u.avatar || '🧑‍🎤',
                    level: u.level || 1,
                    total_reps: u.total_reps || 0,
                    guild_name: g.name || ''
                };
            });
            return res.json({ success: true, applications });
        }
    } catch (err) {
        res.status(500).json({ error: err.message });
    }
});

// G4. PHÊ DUYỆT ĐƠN XIN GIA NHẬP (Chủ Bang chấp thuận)
app.post('/api/guilds/approve-application', async (req, res) => {
    const { leaderUsername, applicationId } = req.body;
    try {
        if (!useFallback) {
            const [appRows] = await pool.query('SELECT * FROM guild_join_requests WHERE id = ?', [applicationId]);
            if (appRows.length === 0) return res.status(404).json({ error: 'Không tìm thấy đơn xin gia nhập!' });
            const application = appRows[0];

            // Thêm vào thành viên bang
            await pool.query('INSERT IGNORE INTO guild_members (guild_id, user_id, role) VALUES (?, ?, "MEMBER")',
                [application.guild_id, application.user_id]);

            // Cập nhật trạng thái đơn
            await pool.query('UPDATE guild_join_requests SET status = "ACCEPTED" WHERE id = ?', [applicationId]);
            // Xóa các đơn xin gia nhập bang khác của người chơi này
            await pool.query('DELETE FROM guild_join_requests WHERE user_id = ? AND id != ?', [application.user_id, applicationId]);

            const [applicant] = await pool.query('SELECT username FROM users WHERE id = ?', [application.user_id]);
            const applicantName = applicant.length > 0 ? applicant[0].username : 'Thành viên mới';
            return res.json({ success: true, message: `Đã phê duyệt ${applicantName} gia nhập bang hội!` });
        } else {
            if (!memoryDB.guild_join_requests) memoryDB.guild_join_requests = [];
            const appIdx = memoryDB.guild_join_requests.findIndex(r => r.id === parseInt(applicationId));
            if (appIdx === -1) return res.status(404).json({ error: 'Không tìm thấy đơn xin gia nhập!' });
            const application = memoryDB.guild_join_requests[appIdx];

            // Thêm vào guild_members
            if (!memoryDB.guild_members) memoryDB.guild_members = [];
            if (!memoryDB.guild_members.some(m => m.user_id === application.user_id)) {
                memoryDB.guild_members.push({
                    id: memoryDB.guild_members.length + 1,
                    guild_id: application.guild_id,
                    user_id: application.user_id,
                    role: 'MEMBER'
                });
            }

            memoryDB.guild_join_requests.splice(appIdx, 1);
            // Xóa đơn xin khác
            memoryDB.guild_join_requests = memoryDB.guild_join_requests.filter(r => r.user_id !== application.user_id);

            const user = memoryDB.users.find(u => u.id === application.user_id);
            const applicantName = user ? user.username : 'Thành viên mới';
            return res.json({ success: true, message: `Đã phê duyệt ${applicantName} gia nhập bang hội!` });
        }
    } catch (err) {
        res.status(500).json({ error: err.message });
    }
});

// G5. TỪ CHỐI ĐƠN XIN GIA NHẬP (Chủ Bang từ chối)
app.post('/api/guilds/reject-application', async (req, res) => {
    const { leaderUsername, applicationId } = req.body;
    try {
        if (!useFallback) {
            await pool.query('UPDATE guild_join_requests SET status = "REJECTED" WHERE id = ?', [applicationId]);
            return res.json({ success: true, message: 'Đã từ chối đơn xin gia nhập bang hội.' });
        } else {
            if (!memoryDB.guild_join_requests) memoryDB.guild_join_requests = [];
            const appIdx = memoryDB.guild_join_requests.findIndex(r => r.id === parseInt(applicationId));
            if (appIdx !== -1) {
                memoryDB.guild_join_requests.splice(appIdx, 1);
            }
            return res.json({ success: true, message: 'Đã từ chối đơn xin gia nhập bang hội.' });
        }
    } catch (err) {
        res.status(500).json({ error: err.message });
    }
});

// G6. CHỦ BANG PHONG CHỨC VỤ (PHÓ BANG / CHỦ BANG / THÀNH VIÊN)
app.post('/api/guilds/member/role', async (req, res) => {
    const { actorUsername, targetUserId, newRole } = req.body;
    try {
        if (!useFallback) {
            const [actors] = await pool.query('SELECT id FROM users WHERE username = ?', [actorUsername]);
            if (actors.length === 0) return res.status(404).json({ error: 'Không tìm thấy người thực hiện!' });
            const actorId = actors[0].id;
            const [actorMem] = await pool.query('SELECT guild_id, role FROM guild_members WHERE user_id = ?', [actorId]);
            if (actorMem.length === 0 || actorMem[0].role !== 'LEADER') {
                return res.status(403).json({ error: 'Chỉ Chủ bang mới có quyền phong chức!' });
            }
            const guildId = actorMem[0].guild_id;
            if (newRole === 'LEADER') {
                await pool.query('UPDATE guilds SET leader_id = ? WHERE id = ?', [targetUserId, guildId]);
                await pool.query('UPDATE guild_members SET role = "MEMBER" WHERE guild_id = ? AND user_id = ?', [guildId, actorId]);
                await pool.query('UPDATE guild_members SET role = "LEADER" WHERE guild_id = ? AND user_id = ?', [guildId, targetUserId]);
            } else {
                await pool.query('UPDATE guild_members SET role = ? WHERE guild_id = ? AND user_id = ?', [newRole, guildId, targetUserId]);
            }
            return res.json({ success: true });
        } else {
            const actor = memoryDB.users.find(u => u.username.toLowerCase() === (actorUsername || '').toLowerCase());
            if (!actor) return res.status(404).json({ error: 'Không tìm thấy người thực hiện!' });
            const actorMem = (memoryDB.guild_members || []).find(m => m.user_id === actor.id);
            if (!actorMem || actorMem.role !== 'LEADER') {
                return res.status(403).json({ error: 'Chỉ Chủ bang mới có quyền phong chức!' });
            }
            const targetMem = (memoryDB.guild_members || []).find(m => m.guild_id === actorMem.guild_id && m.user_id === parseInt(targetUserId));
            if (!targetMem) return res.status(404).json({ error: 'Không tìm thấy thành viên!' });
            if (newRole === 'LEADER') {
                const g = (memoryDB.guilds || []).find(x => x.id === actorMem.guild_id);
                if (g) g.leader_id = parseInt(targetUserId);
                actorMem.role = 'MEMBER';
                targetMem.role = 'LEADER';
            } else {
                targetMem.role = newRole;
            }
            return res.json({ success: true });
        }
    } catch (err) {
        res.status(500).json({ error: err.message });
    }
});

// G7. CHỦ BANG & PHÓ BANG KICK THÀNH VIÊN RA KHỎI BANG
app.post('/api/guilds/member/kick', async (req, res) => {
    const { actorUsername, targetUserId } = req.body;
    try {
        if (!useFallback) {
            const [actors] = await pool.query('SELECT id FROM users WHERE username = ?', [actorUsername]);
            if (actors.length === 0) return res.status(404).json({ error: 'Không tìm thấy người thực hiện!' });
            const actorId = actors[0].id;
            const [actorMem] = await pool.query('SELECT guild_id, role FROM guild_members WHERE user_id = ?', [actorId]);
            if (actorMem.length === 0 || (actorMem[0].role !== 'LEADER' && actorMem[0].role !== 'VICE_LEADER')) {
                return res.status(403).json({ error: 'Chỉ Chủ bang và Phó bang mới có quyền kick thành viên!' });
            }
            await pool.query('DELETE FROM guild_members WHERE guild_id = ? AND user_id = ? AND role != "LEADER"', [actorMem[0].guild_id, targetUserId]);
            return res.json({ success: true });
        } else {
            const actor = memoryDB.users.find(u => u.username.toLowerCase() === (actorUsername || '').toLowerCase());
            if (!actor) return res.status(404).json({ error: 'Không tìm thấy người thực hiện!' });
            const actorMem = (memoryDB.guild_members || []).find(m => m.user_id === actor.id);
            if (!actorMem || (actorMem.role !== 'LEADER' && actorMem.role !== 'VICE_LEADER')) {
                return res.status(403).json({ error: 'Chỉ Chủ bang và Phó bang mới có quyền kick thành viên!' });
            }
            memoryDB.guild_members = (memoryDB.guild_members || []).filter(
                m => !(m.guild_id === actorMem.guild_id && m.user_id === parseInt(targetUserId) && m.role !== 'LEADER')
            );
            return res.json({ success: true });
        }
    } catch (err) {
        res.status(500).json({ error: err.message });
    }
});

// D. BẢNG XẾP HẠNG THẾ GIỚI (World Leaderboard theo Lực Chiến, Cấp Độ, Reps, Streak)
app.get('/api/leaderboard', async (req, res) => {
    const { username, sortBy = 'CP' } = req.query;
    try {
        if (!useFallback) {
            let orderClause = 'combat_power DESC';
            if (sortBy === 'LEVEL') orderClause = 'u.level DESC, combat_power DESC';
            else if (sortBy === 'REPS') orderClause = 'u.total_reps DESC, combat_power DESC';
            else if (sortBy === 'STREAK') orderClause = 'u.streak DESC, combat_power DESC';

            let currentUserId = null;
            if (username) {
                const [users] = await pool.query('SELECT id FROM users WHERE username = ?', [username]);
                if (users.length > 0) currentUserId = users[0].id;
            }

            const [rows] = await pool.query(`
                SELECT u.id, u.username, u.avatar, u.level, u.streak, u.total_reps,
                    (50 + u.total_reps * 25 + u.level * 30) AS combat_power,
                    CASE 
                        WHEN u.level < 3 THEN 'Tân Binh'
                        WHEN u.level < 6 THEN 'Võ Tăng'
                        WHEN u.level < 10 THEN 'Chiến Binh'
                        ELSE 'Huyền Thoại'
                    END AS title,
                    ${currentUserId ? `(EXISTS (SELECT 1 FROM friends WHERE user_id = ${currentUserId} AND friend_id = u.id))` : 'FALSE'} AS is_friend,
                    ${currentUserId ? `(u.id = ${currentUserId})` : 'FALSE'} AS is_current_user
                FROM users u
                ORDER BY ${orderClause}
                LIMIT 50
            `);

            const leaderboard = rows.map((r, idx) => ({
                rank: idx + 1,
                id: r.id,
                username: r.username,
                avatar: r.avatar || '🧑‍🎤',
                level: r.level,
                combatPower: r.combat_power,
                totalReps: r.total_reps,
                streak: r.streak,
                title: r.title,
                isFriend: Boolean(r.is_friend),
                isCurrentUser: Boolean(r.is_current_user)
            }));

            return res.json({ success: true, sortBy, leaderboard });
        } else {
            let currentUserId = null;
            if (username) {
                const found = memoryDB.users.find(u => u.username.toLowerCase() === username.toLowerCase());
                if (found) currentUserId = found.id;
            }

            let sorted = [...memoryDB.users].map(u => ({
                ...u,
                combat_power: 50 + u.total_reps * 25 + u.level * 30,
                title: u.level < 3 ? 'Tân Binh' : u.level < 6 ? 'Võ Tăng' : u.level < 10 ? 'Chiến Binh' : 'Huyền Thoại',
                is_friend: currentUserId && memoryDB.friends ? memoryDB.friends.some(f => f.user_id === currentUserId && f.friend_id === u.id) : false,
                is_current_user: currentUserId ? u.id === currentUserId : false
            }));

            if (sortBy === 'LEVEL') sorted.sort((a, b) => b.level - a.level || b.combat_power - a.combat_power);
            else if (sortBy === 'REPS') sorted.sort((a, b) => b.total_reps - a.total_reps || b.combat_power - a.combat_power);
            else if (sortBy === 'STREAK') sorted.sort((a, b) => b.streak - a.streak || b.combat_power - a.combat_power);
            else sorted.sort((a, b) => b.combat_power - a.combat_power);

            const leaderboard = sorted.map((u, idx) => ({
                rank: idx + 1,
                id: u.id,
                username: u.username,
                avatar: u.avatar || '🧑‍🎤',
                level: u.level,
                combatPower: u.combat_power,
                totalReps: u.total_reps,
                streak: u.streak,
                title: u.title,
                isFriend: Boolean(u.is_friend),
                isCurrentUser: Boolean(u.is_current_user)
            }));

            return res.json({ success: true, sortBy, leaderboard });
        }
    } catch (err) {
        res.status(500).json({ error: err.message });
    }
});

// ====================================================================
// G. BOSS THẾ GIỚI BANG HỘI (GUILD WORLD BOSS RAID APIs)
// ====================================================================

// Danh mục các Siêu Trùm Thế Giới xoay tua
const WORLD_BOSS_TEMPLATES = [
    {
        bossId: 'boss_nether_dragon',
        name: 'Hắc Long Viễn Cổ - Nidhogg',
        title: 'SIÊU TRÙM THẾ GIỚI BANG HỘI',
        avatar: '🐉',
        maxHp: 500000,
        rewardGold: 15000,
        rewardGems: 350,
        rewardItemId: 'weapon_dragon_slayer',
        rewardItemName: 'Đại Đao Trảm Long'
    },
    {
        bossId: 'boss_inferno_titan',
        name: 'Cự Nhân Hỏa Ngục - Surtr',
        title: 'SIÊU TRÙM THẾ GIỚI BANG HỘI',
        avatar: '🌋',
        maxHp: 650000,
        rewardGold: 18000,
        rewardGems: 400,
        rewardItemId: 'armor_dragon_scale',
        rewardItemName: 'Long Lân Thần Giáp'
    },
    {
        bossId: 'boss_void_behemoth',
        name: 'Thần Thú Hư Không - Leviathan',
        title: 'SIÊU TRÙM THẾ GIỚI BANG HỘI',
        avatar: '🐲',
        maxHp: 800000,
        rewardGold: 22000,
        rewardGems: 500,
        rewardItemId: 'amulet_boss_heart',
        rewardItemName: 'Trái Tim Hắc Long'
    }
];

// 1. Lấy thông tin Boss Thế Giới hiện tại của Bang và danh sách đóng góp sát thương
app.get('/api/guild/boss', async (req, res) => {
    const guildId = parseInt(req.query.guildId) || 1;
    const username = req.query.username || '';

    try {
        if (!useFallback) {
            // Kiểm tra Boss hiện tại của bang
            let [bosses] = await pool.query(
                'SELECT * FROM guild_boss WHERE guild_id = ? ORDER BY id DESC LIMIT 1',
                [guildId]
            );

            let boss = bosses.length > 0 ? bosses[0] : null;
            if (!boss) {
                // Tạo mới boss mặc định nếu chưa có
                const tpl = WORLD_BOSS_TEMPLATES[0];
                const [ins] = await pool.query(
                    `INSERT INTO guild_boss (guild_id, boss_id, boss_name, boss_title, boss_avatar, max_hp, current_hp, status, reward_gold, reward_gems, reward_item_id)
                     VALUES (?, ?, ?, ?, ?, ?, ?, 'ACTIVE', ?, ?, ?)`,
                    [guildId, tpl.bossId, tpl.name, tpl.title, tpl.avatar, tpl.maxHp, tpl.maxHp, tpl.rewardGold, tpl.rewardGems, tpl.rewardItemId]
                );
                const [created] = await pool.query('SELECT * FROM guild_boss WHERE id = ?', [ins.insertId]);
                boss = created[0];
            }

            // Lấy danh sách thành viên đóng góp sát thương
            const [rows] = await pool.query(`
                SELECT gbd.user_id, u.username, u.avatar, u.level, gbd.damage, gbd.reps_contributed, gbd.has_claimed_defeat_reward
                FROM guild_boss_damage gbd
                JOIN users u ON gbd.user_id = u.id
                WHERE gbd.boss_db_id = ?
                ORDER BY gbd.damage DESC
            `, [boss.id]);

            const totalDamageDealt = rows.reduce((acc, r) => acc + (r.damage || 0), 0);
            const contributors = rows.map((r, idx) => ({
                userId: r.user_id,
                username: r.username,
                avatar: r.avatar || '🧑‍🎤',
                level: r.level,
                damage: r.damage,
                reps: r.reps_contributed,
                percentage: totalDamageDealt > 0 ? parseFloat(((r.damage / totalDamageDealt) * 100).toFixed(1)) : 0,
                rank: idx + 1,
                hasClaimed: Boolean(r.has_claimed_defeat_reward)
            }));

            // Tìm thông tin đóng góp của người chơi hiện tại
            let myContribution = { damage: 0, reps: 0, percentage: 0, rank: 0, hasClaimedDefeatReward: false };
            if (username) {
                const found = contributors.find(c => c.username.toLowerCase() === username.toLowerCase());
                if (found) {
                    myContribution = {
                        damage: found.damage,
                        reps: found.reps,
                        percentage: found.percentage,
                        rank: found.rank,
                        hasClaimedDefeatReward: found.hasClaimed
                    };
                }
            }

            // Lấy thông tin chi tiết vật phẩm phần thưởng
            const [itemRows] = await pool.query('SELECT name FROM items WHERE id = ?', [boss.reward_item_id]);
            const rewardItemName = itemRows.length > 0 ? itemRows[0].name : 'Vật Phẩm Huyền Thoại';

            return res.json({
                success: true,
                boss: {
                    id: boss.id,
                    guildId: boss.guild_id,
                    bossId: boss.boss_id,
                    name: boss.boss_name,
                    title: boss.boss_title,
                    avatar: boss.boss_avatar,
                    maxHp: boss.max_hp,
                    currentHp: boss.current_hp,
                    status: boss.status,
                    rewardGold: boss.reward_gold,
                    rewardGems: boss.reward_gems,
                    rewardItemId: boss.reward_item_id,
                    rewardItemName: rewardItemName
                },
                contributors,
                myContribution
            });
        } else {
            // Chế độ In-Memory Fallback
            if (!memoryDB.guild_bosses) memoryDB.guild_bosses = [];
            let boss = memoryDB.guild_bosses.slice().reverse().find(b => b.guild_id == guildId);
            if (!boss) {
                const tpl = WORLD_BOSS_TEMPLATES[0];
                boss = {
                    id: memoryDB.guild_bosses.length + 1,
                    guild_id: guildId,
                    boss_id: tpl.bossId,
                    boss_name: tpl.name,
                    boss_title: tpl.title,
                    boss_avatar: tpl.avatar,
                    max_hp: tpl.maxHp,
                    current_hp: tpl.maxHp,
                    status: 'ACTIVE',
                    reward_gold: tpl.rewardGold,
                    reward_gems: tpl.rewardGems,
                    reward_item_id: tpl.rewardItemId
                };
                memoryDB.guild_bosses.push(boss);
            }

            if (!memoryDB.guild_boss_damage) memoryDB.guild_boss_damage = [];
            const damages = memoryDB.guild_boss_damage.filter(d => d.boss_db_id === boss.id);
            damages.sort((a, b) => b.damage - a.damage);

            const totalDamageDealt = damages.reduce((acc, d) => acc + d.damage, 0);
            const contributors = damages.map((d, idx) => {
                const u = memoryDB.users.find(usr => usr.id === d.user_id) || { username: 'Anh Hùng', avatar: '🧑‍🎤', level: 1 };
                return {
                    userId: d.user_id,
                    username: u.username,
                    avatar: u.avatar || '🧑‍🎤',
                    level: u.level || 1,
                    damage: d.damage,
                    reps: d.reps_contributed || 0,
                    percentage: totalDamageDealt > 0 ? parseFloat(((d.damage / totalDamageDealt) * 100).toFixed(1)) : 0,
                    rank: idx + 1,
                    hasClaimed: Boolean(d.has_claimed_defeat_reward)
                };
            });

            let myContribution = { damage: 0, reps: 0, percentage: 0, rank: 0, hasClaimedDefeatReward: false };
            if (username) {
                const found = contributors.find(c => c.username.toLowerCase() === username.toLowerCase());
                if (found) {
                    myContribution = {
                        damage: found.damage,
                        reps: found.reps,
                        percentage: found.percentage,
                        rank: found.rank,
                        hasClaimedDefeatReward: found.hasClaimed
                    };
                }
            }

            const item = (memoryDB.items || []).find(it => it.id === boss.reward_item_id);
            const rewardItemName = item ? item.name : 'Vật Phẩm Huyền Thoại';

            return res.json({
                success: true,
                boss: {
                    id: boss.id,
                    guildId: boss.guild_id,
                    bossId: boss.boss_id,
                    name: boss.boss_name,
                    title: boss.boss_title,
                    avatar: boss.boss_avatar,
                    maxHp: boss.max_hp,
                    currentHp: boss.current_hp,
                    status: boss.status,
                    rewardGold: boss.reward_gold,
                    rewardGems: boss.reward_gems,
                    rewardItemId: boss.reward_item_id,
                    rewardItemName: rewardItemName
                },
                contributors,
                myContribution
            });
        }
    } catch (err) {
        res.status(500).json({ error: err.message });
    }
});

// 2. Tấn công Boss Thế Giới (Góp sát thương từ buổi tập)
app.post('/api/guild/boss/attack', async (req, res) => {
    const { guildId, username, damage, reps, exercise } = req.body;
    const dmg = Math.max(1, parseInt(damage) || 100);
    const repCount = Math.max(1, parseInt(reps) || 1);

    try {
        if (!useFallback) {
            const [users] = await pool.query('SELECT id, gold, xp, total_reps FROM users WHERE username = ?', [username]);
            if (users.length === 0) return res.status(404).json({ error: 'Không tìm thấy người chơi!' });
            const user = users[0];

            let [bosses] = await pool.query(
                'SELECT * FROM guild_boss WHERE guild_id = ? AND status = "ACTIVE" ORDER BY id DESC LIMIT 1',
                [guildId]
            );

            if (bosses.length === 0) {
                return res.status(400).json({ error: 'Boss hiện tại đã bị tiêu diệt hoặc chưa được triệu hồi!' });
            }
            const boss = bosses[0];

            // Trừ máu Boss
            const newHp = Math.max(0, boss.current_hp - dmg);
            const isDefeated = newHp === 0;

            await pool.query(
                'UPDATE guild_boss SET current_hp = ?, status = ?, defeated_at = ? WHERE id = ?',
                [newHp, isDefeated ? 'DEFEATED' : 'ACTIVE', isDefeated ? new Date() : null, boss.id]
            );

            // Ghi nhận sát thương đóng góp của thành viên
            await pool.query(`
                INSERT INTO guild_boss_damage (guild_id, boss_db_id, user_id, damage, reps_contributed)
                VALUES (?, ?, ?, ?, ?)
                ON DUPLICATE KEY UPDATE
                    damage = damage + VALUES(damage),
                    reps_contributed = reps_contributed + VALUES(reps_contributed)
            `, [guildId, boss.id, user.id, dmg, repCount]);

            // Thưởng nhanh cho thành viên mỗi lượt tập: vàng = reps * 2, xp = reps * 5
            const effortGold = repCount * 2;
            const effortXp = repCount * 5;
            await pool.query(
                'UPDATE users SET gold = gold + ?, xp = xp + ?, total_reps = total_reps + ? WHERE id = ?',
                [effortGold, effortXp, repCount, user.id]
            );

            // Ghi log vào workouts
            await pool.query(
                'INSERT INTO workouts (user_id, exercise, reps, score, xp_earned, gold_earned) VALUES (?, ?, ?, ?, ?, ?)',
                [user.id, exercise || 'SQUAT', repCount, dmg, effortXp, effortGold]
            );

            return res.json({
                success: true,
                message: isDefeated ? `🎉 Tuyệt đỉnh! Bạn và bang hội đã kết liễu ${boss.boss_name}!` : `⚔️ Đã gây ${dmg} sát thương lên ${boss.boss_name}!`,
                damageDealt: dmg,
                reps: repCount,
                bossRemainingHp: newHp,
                isDefeated: isDefeated,
                effortGold,
                effortXp
            });
        } else {
            // Fallback in-memory
            const user = memoryDB.users.find(u => u.username.toLowerCase() === username.toLowerCase());
            if (!user) return res.status(404).json({ error: 'Không tìm thấy người chơi!' });

            if (!memoryDB.guild_bosses) memoryDB.guild_bosses = [];
            let boss = memoryDB.guild_bosses.slice().reverse().find(b => b.guild_id == guildId && b.status === 'ACTIVE');
            if (!boss) return res.status(400).json({ error: 'Boss hiện tại đã bị tiêu diệt hoặc chưa được triệu hồi!' });

            const newHp = Math.max(0, boss.current_hp - dmg);
            const isDefeated = newHp === 0;
            boss.current_hp = newHp;
            if (isDefeated) {
                boss.status = 'DEFEATED';
                boss.defeated_at = new Date().toISOString();
            }

            if (!memoryDB.guild_boss_damage) memoryDB.guild_boss_damage = [];
            let record = memoryDB.guild_boss_damage.find(d => d.boss_db_id === boss.id && d.user_id === user.id);
            if (record) {
                record.damage += dmg;
                record.reps_contributed = (record.reps_contributed || 0) + repCount;
            } else {
                memoryDB.guild_boss_damage.push({
                    id: memoryDB.guild_boss_damage.length + 1,
                    guild_id: guildId,
                    boss_db_id: boss.id,
                    user_id: user.id,
                    damage: dmg,
                    reps_contributed: repCount,
                    has_claimed_defeat_reward: false
                });
            }

            const effortGold = repCount * 2;
            const effortXp = repCount * 5;
            user.gold += effortGold;
            user.xp += effortXp;
            user.total_reps += repCount;

            return res.json({
                success: true,
                message: isDefeated ? `🎉 Tuyệt đỉnh! Bạn và bang hội đã kết liễu ${boss.boss_name}!` : `⚔️ Đã gây ${dmg} sát thương lên ${boss.boss_name}!`,
                damageDealt: dmg,
                reps: repCount,
                bossRemainingHp: newHp,
                isDefeated: isDefeated,
                effortGold,
                effortXp
            });
        }
    } catch (err) {
        res.status(500).json({ error: err.message });
    }
});

// 3. Nhận phần thưởng siêu hậu hĩnh khi Boss Thế Giới bị tiêu diệt
app.post('/api/guild/boss/claim', async (req, res) => {
    const { guildId, username } = req.body;

    try {
        if (!useFallback) {
            const [users] = await pool.query('SELECT id FROM users WHERE username = ?', [username]);
            if (users.length === 0) return res.status(404).json({ error: 'Không tìm thấy người chơi!' });
            const user = users[0];

            const [bosses] = await pool.query(
                'SELECT * FROM guild_boss WHERE guild_id = ? AND status = "DEFEATED" ORDER BY id DESC LIMIT 1',
                [guildId]
            );
            if (bosses.length === 0) return res.status(400).json({ error: 'Boss chưa bị tiêu diệt, hãy cùng bang hội tiếp tục chiến đấu!' });
            const boss = bosses[0];

            const [damageRows] = await pool.query(
                'SELECT * FROM guild_boss_damage WHERE boss_db_id = ? AND user_id = ?',
                [boss.id, user.id]
            );
            if (damageRows.length === 0) return res.status(400).json({ error: 'Bạn chưa góp sát thương cho chiến dịch diệt Boss này!' });
            if (damageRows[0].has_claimed_defeat_reward) return res.status(400).json({ error: 'Bạn đã nhận phần thưởng cho lần diệt Boss này rồi!' });

            // Trao thưởng Vàng & Kim Cương
            await pool.query('UPDATE users SET gold = gold + ?, gems = gems + ? WHERE id = ?', [boss.reward_gold, boss.reward_gems, user.id]);

            // Trao Trang Bị Huyền Thoại vào kho đồ
            if (boss.reward_item_id) {
                await pool.query('INSERT INTO user_inventory (user_id, item_id, is_equipped) VALUES (?, ?, FALSE)', [user.id, boss.reward_item_id]);
            }

            // Đánh dấu đã nhận thưởng
            await pool.query('UPDATE guild_boss_damage SET has_claimed_defeat_reward = TRUE WHERE boss_db_id = ? AND user_id = ?', [boss.id, user.id]);

            const [itemRows] = await pool.query('SELECT name, icon FROM items WHERE id = ?', [boss.reward_item_id]);
            const itemName = itemRows.length > 0 ? itemRows[0].name : 'Vật Phẩm Huyền Thoại';
            const itemIcon = itemRows.length > 0 ? itemRows[0].icon : '🎁';

            return res.json({
                success: true,
                message: `🎉 Chúc mừng! Bạn nhận được ${boss.reward_gold} Vàng, ${boss.reward_gems} Kim Cương và ${itemIcon} ${itemName}!`,
                rewardGold: boss.reward_gold,
                rewardGems: boss.reward_gems,
                rewardItemId: boss.reward_item_id,
                rewardItemName: itemName
            });
        } else {
            const user = memoryDB.users.find(u => u.username.toLowerCase() === username.toLowerCase());
            if (!user) return res.status(404).json({ error: 'Không tìm thấy người chơi!' });

            let boss = (memoryDB.guild_bosses || []).slice().reverse().find(b => b.guild_id == guildId && b.status === 'DEFEATED');
            if (!boss) return res.status(400).json({ error: 'Boss chưa bị tiêu diệt, hãy cùng bang hội tiếp tục chiến đấu!' });

            let record = (memoryDB.guild_boss_damage || []).find(d => d.boss_db_id === boss.id && d.user_id === user.id);
            if (!record) return res.status(400).json({ error: 'Bạn chưa góp sát thương cho chiến dịch diệt Boss này!' });
            if (record.has_claimed_defeat_reward) return res.status(400).json({ error: 'Bạn đã nhận phần thưởng rồi!' });

            user.gold += boss.reward_gold;
            user.gems += boss.reward_gems;
            record.has_claimed_defeat_reward = true;

            if (boss.reward_item_id) {
                if (!memoryDB.inventory) memoryDB.inventory = [];
                memoryDB.inventory.push({
                    id: memoryDB.inventory.length + 1,
                    user_id: user.id,
                    item_id: boss.reward_item_id,
                    is_equipped: 0
                });
            }

            const item = (memoryDB.items || []).find(i => i.id === boss.reward_item_id);
            const itemName = item ? item.name : 'Vật Phẩm Huyền Thoại';

            return res.json({
                success: true,
                message: `🎉 Chúc mừng! Bạn nhận được ${boss.reward_gold} Vàng, ${boss.reward_gems} Kim Cương và ${itemName}!`,
                rewardGold: boss.reward_gold,
                rewardGems: boss.reward_gems,
                rewardItemId: boss.reward_item_id,
                rewardItemName: itemName
            });
        }
    } catch (err) {
        res.status(500).json({ error: err.message });
    }
});

// 4. Triệu hồi Boss Thế Giới mới sau khi boss cũ bị hạ gục
app.post('/api/guild/boss/summon', async (req, res) => {
    const { guildId, username } = req.body;
    try {
        // Chọn ngẫu nhiên hoặc xoay tua 1 Siêu Boss trong danh sách
        const nextTemplate = WORLD_BOSS_TEMPLATES[Math.floor(Math.random() * WORLD_BOSS_TEMPLATES.length)];

        if (!useFallback) {
            const [ins] = await pool.query(
                `INSERT INTO guild_boss (guild_id, boss_id, boss_name, boss_title, boss_avatar, max_hp, current_hp, status, reward_gold, reward_gems, reward_item_id)
                 VALUES (?, ?, ?, ?, ?, ?, ?, 'ACTIVE', ?, ?, ?)`,
                [guildId, nextTemplate.bossId, nextTemplate.name, nextTemplate.title, nextTemplate.avatar, nextTemplate.maxHp, nextTemplate.maxHp, nextTemplate.rewardGold, nextTemplate.rewardGems, nextTemplate.rewardItemId]
            );

            return res.json({
                success: true,
                message: `🔥 Tiếng gầm thét rung chuyển! ${nextTemplate.name} đã giáng lâm khiêu chiến bang hội!`,
                bossId: ins.insertId
            });
        } else {
            const newBoss = {
                id: (memoryDB.guild_bosses || []).length + 1,
                guild_id: guildId,
                boss_id: nextTemplate.bossId,
                boss_name: nextTemplate.name,
                boss_title: nextTemplate.title,
                boss_avatar: nextTemplate.avatar,
                max_hp: nextTemplate.maxHp,
                current_hp: nextTemplate.maxHp,
                status: 'ACTIVE',
                reward_gold: nextTemplate.rewardGold,
                reward_gems: nextTemplate.rewardGems,
                reward_item_id: nextTemplate.rewardItemId
            };
            if (!memoryDB.guild_bosses) memoryDB.guild_bosses = [];
            memoryDB.guild_bosses.push(newBoss);

            return res.json({
                success: true,
                message: `🔥 Tiếng gầm thét rung chuyển! ${nextTemplate.name} đã giáng lâm khiêu chiến bang hội!`,
                bossId: newBoss.id
            });
        }
    } catch (err) {
        res.status(500).json({ error: err.message });
    }
});


// =========================================================================
// 12. ADMIN API ENDPOINTS (FR8.1, FR8.2, FR8.3, UC08)
// =========================================================================

app.get('/api/admin/overview', async (req, res) => {
    try {
        let totalUsers = 1;
        let totalReps = 0;
        let totalWorkouts = 0;
        let dau = 1;
        let usersList = [];
        let itemsList = [];

        if (!useFallback) {
            const [uRows] = await pool.query('SELECT COUNT(*) as cnt, SUM(total_reps) as sumReps FROM users');
            totalUsers = uRows[0].cnt || 1;
            totalReps = uRows[0].sumReps || 0;

            const [wRows] = await pool.query('SELECT COUNT(*) as cnt FROM workouts');
            totalWorkouts = wRows[0].cnt || 0;

            const [allU] = await pool.query('SELECT id, username, email, level, xp, gold, gems, streak, total_reps, role, status, avatar FROM users ORDER BY id ASC');
            usersList = allU;

            const [allI] = await pool.query('SELECT * FROM items ORDER BY price_gold ASC');
            itemsList = allI;
        } else {
            totalUsers = memoryDB.users.length;
            totalReps = memoryDB.users.reduce((acc, u) => acc + (u.total_reps || 0), 0);
            totalWorkouts = memoryDB.workouts.length;
            usersList = memoryDB.users;
            itemsList = memoryDB.items;
        }

        const totalCalories = Math.round(totalReps * 0.8);
        return res.json({
            overview: {
                totalUsers,
                dau: Math.max(dau, 2),
                totalReps,
                totalCalories,
                totalWorkouts,
                winRate: 89.4
            },
            users: usersList,
            items: itemsList
        });
    } catch (err) {
        res.status(500).json({ error: err.message });
    }
});

app.post('/api/admin/users/lock', async (req, res) => {
    const { userId, status, reason } = req.body;
    try {
        if (!useFallback) {
            await pool.query('UPDATE users SET status = ? WHERE id = ?', [status, userId]);
        } else {
            const u = memoryDB.users.find(x => x.id === userId);
            if (u) {
                u.status = status;
                u.lock_reason = reason;
            }
        }
        res.json({ success: true, message: 'Đã cập nhật trạng thái tài khoản!' });
    } catch (err) {
        res.status(500).json({ error: err.message });
    }
});

// Cập nhật vai trò Role của người chơi (User <-> Admin)
app.post('/api/admin/users/update', async (req, res) => {
    const { username, role } = req.body;
    try {
        const targetRole = role || 'User';
        if (!useFallback) {
            await pool.query('UPDATE users SET role = ? WHERE LOWER(username) = LOWER(?)', [targetRole, username]);
        } else {
            const u = memoryDB.users.find(x => x.username.toLowerCase() === (username || '').toLowerCase());
            if (u) {
                u.role = targetRole;
            } else {
                memoryDB.users.push({
                    id: memoryDB.users.length + 1,
                    username,
                    role: targetRole,
                    avatar: '🧑‍🎤',
                    status: 1,
                    level: 1,
                    gold: 100,
                    gems: 0,
                    xp: 0,
                    streak: 1,
                    total_reps: 0,
                    stage: 1
                });
            }
        }
        console.log(`[Admin API] ✅ Đã cập nhật quyền cho '${username}' -> '${targetRole}'`);
        res.json({ success: true, message: `Đã cập nhật role của ${username} thành ${targetRole}` });
    } catch (err) {
        res.status(500).json({ error: err.message });
    }
});

// Khóa tài khoản do nghi vấn gian lận
app.post('/api/admin/anti-cheat/ban', async (req, res) => {
    const { username, reason } = req.body;
    try {
        if (!useFallback) {
            await pool.query('UPDATE users SET status = 0, lock_reason = ? WHERE LOWER(username) = LOWER(?)', [reason || 'Khóa bởi Admin', username]);
        } else {
            const u = memoryDB.users.find(x => x.username.toLowerCase() === (username || '').toLowerCase());
            if (u) {
                u.status = 0;
                u.lock_reason = reason || 'Khóa bởi Admin';
            }
        }
        console.log(`[Admin Anti-Cheat] 🚫 Đã khóa tài khoản '${username}'. Lý do: ${reason}`);
        res.json({ success: true, message: `Đã khóa tài khoản ${username} thành công!` });
    } catch (err) {
        res.status(500).json({ error: err.message });
    }
});

// Lưu cấu hình quái vật từ Admin
app.post('/api/admin/monsters/save', async (req, res) => {
    const { id, name, maxHp, expReward, goldReward } = req.body;
    console.log(`[Admin API] 🐉 Cập nhật quái vật ${name}: HP=${maxHp}, EXP=${expReward}, Gold=${goldReward}`);
    res.json({ success: true, message: `Đã cập nhật quái vật ${name} thành công!` });
});

// Thêm / Sửa vật phẩm Cửa hàng từ Admin
app.post('/api/admin/items/save', async (req, res) => {
    const { id, name, slot, rarity, priceGold, priceGems, bonusStr, bonusEnd, bonusPre, bonusLuck, description, icon } = req.body;
    if (!id || !name) {
        return res.status(400).json({ error: 'Thiếu mã hoặc tên vật phẩm' });
    }
    const itemObj = {
        id,
        name,
        slot: slot || 'WEAPON',
        rarity: rarity || 'COMMON',
        price_gold: Number(priceGold) || 0,
        price_gems: Number(priceGems) || 0,
        bonus_str: Number(bonusStr) || 0,
        bonus_end: Number(bonusEnd) || 0,
        bonus_pre: Number(bonusPre) || 0,
        bonus_luck: Number(bonusLuck) || 0,
        description: description || '',
        icon: icon || '⚔️'
    };
    const existingIdx = memoryDB.items.findIndex(i => i.id === id);
    if (existingIdx >= 0) {
        memoryDB.items[existingIdx] = itemObj;
    } else {
        memoryDB.items.push(itemObj);
    }
    console.log(`[Admin API] 🛒 Lưu vật phẩm Cửa hàng: ${name} (${id}) - Giá: ${itemObj.price_gold} Vàng`);
    res.json({ success: true, item: itemObj });
});

// Xóa vật phẩm Cửa hàng từ Admin
app.post('/api/admin/items/delete', async (req, res) => {
    const { id } = req.body;
    memoryDB.items = memoryDB.items.filter(i => i.id !== id);
    console.log(`[Admin API] 🗑️ Đã xóa vật phẩm Cửa hàng: ${id}`);
    res.json({ success: true });
});

// =========================================================================
// 13. PVP SOLO 1v1 ARENA API ENDPOINTS (REAL PLAYER MATCHMAKING & VIDEO CALL SYNC)
// =========================================================================
if (!memoryDB.pvp_matches) memoryDB.pvp_matches = [];
if (!memoryDB.pvp_queue) memoryDB.pvp_queue = [];
if (!memoryDB.pvp_rooms) memoryDB.pvp_rooms = {};

// Tham gia & duy trì tín hiệu trực tuyến (Heartbeat) trong hàng đợi ghép trận người chơi thật
app.post('/api/pvp/queue/join', (req, res) => {
    const { deviceId, username, avatar, level, attackDamage, exercise, durationSec, resetQueue } = req.body;
    if (!username) return res.status(400).json({ error: 'Thiếu username' });
    const clientKey = (deviceId || username).toLowerCase();

    const now = Date.now();
    // Chỉ giữ các tài khoản đang thực sự trực tuyến trong hàng chờ (gửi tín hiệu trong 15 giây gần nhất)
    memoryDB.pvp_queue = memoryDB.pvp_queue.filter(q => {
        const lastActive = q.lastSeen || q.joinedAt || 0;
        if (q.matchedRoomId) {
            return (now - lastActive) < 45000;
        }
        return (now - lastActive) <= 15000;
    });

    let existingSelf = memoryDB.pvp_queue.find(q => (q.clientKey || q.username.toLowerCase()) === clientKey);

    // Nếu người chơi bắt đầu lượt tìm trận mới, xóa thông tin phòng cũ (nếu phòng đó đã tạo quá 15 giây)
    const reqExercise = String(exercise || 'PUSHUP').toUpperCase();
    const reqDurationSec = Number(durationSec || 30);

    if (existingSelf && existingSelf.matchedRoomId) {
        const oldRoom = memoryDB.pvp_rooms[existingSelf.matchedRoomId];
        if (!oldRoom ||
            oldRoom.forfeitedBy ||
            (resetQueue && (now - oldRoom.createdAt) > 15000) ||
            String(oldRoom.exercise || 'PUSHUP').toUpperCase() !== reqExercise ||
            Number(oldRoom.durationSec || 30) !== reqDurationSec) {
            existingSelf.matchedRoomId = null;
        }
    }

    // Kiểm tra xem tài khoản này vừa được tài khoản online thứ 2 ghép vào phòng (cùng bài tập & thời gian) chưa
    if (existingSelf && existingSelf.matchedRoomId && memoryDB.pvp_rooms[existingSelf.matchedRoomId]) {
        const room = memoryDB.pvp_rooms[existingSelf.matchedRoomId];
        const isP1 = (room.player1.clientKey || room.player1.username.toLowerCase()) === clientKey;
        const opp = isP1 ? room.player2 : room.player1;
        memoryDB.pvp_queue = memoryDB.pvp_queue.filter(q => (q.clientKey || q.username.toLowerCase()) !== clientKey);
        return res.json({
            matched: true,
            roomId: room.roomId,
            exercise: room.exercise,
            durationSec: room.durationSec,
            opponent: opp
        });
    }

    // Tìm một thiết bị / tài khoản người chơi thật khác ĐANG ONLINE & ĐANG CHỜ GHÉP TRẬN CÙNG BÀI TẬP & CÙNG THỜI GIAN
    const waitingOpponent = memoryDB.pvp_queue.find(
        q => (q.clientKey || q.username.toLowerCase()) !== clientKey &&
             !q.matchedRoomId &&
             (now - (q.lastSeen || q.joinedAt || 0)) <= 15000 &&
             String(q.exercise || 'PUSHUP').toUpperCase() === reqExercise &&
             Number(q.durationSec || 30) === reqDurationSec
    );

    if (waitingOpponent) {
        const roomId = `room_${now}_${Math.floor(Math.random() * 1000)}`;
        const roomExercise = reqExercise;
        const roomDurationSec = reqDurationSec;
        const p1 = {
            clientKey: waitingOpponent.clientKey || waitingOpponent.username.toLowerCase(),
            username: waitingOpponent.username,
            avatar: waitingOpponent.avatar || '🧑‍🎤',
            level: waitingOpponent.level || 1,
            attackDamage: waitingOpponent.attackDamage || 50,
            reps: 0,
            score: 0,
            angle: 165,
            hint: 'Đang vào tư thế',
            frameBase64: null
        };
        const p2 = {
            clientKey,
            username,
            avatar: avatar || '🧑‍🎤',
            level: level || 1,
            attackDamage: attackDamage || 50,
            reps: 0,
            score: 0,
            angle: 165,
            hint: 'Đang vào tư thế',
            frameBase64: null
        };
        memoryDB.pvp_rooms[roomId] = {
            roomId,
            exercise: roomExercise,
            durationSec: roomDurationSec,
            player1: p1,
            player2: p2,
            forfeitedBy: '',
            createdAt: now
        };
        waitingOpponent.matchedRoomId = roomId;
        waitingOpponent.lastSeen = now;
        // Xóa tài khoản thứ 2 khỏi hàng chờ vì đã nhận kết quả ghép trận ngay lập tức
        memoryDB.pvp_queue = memoryDB.pvp_queue.filter(q => (q.clientKey || q.username.toLowerCase()) !== clientKey);

        console.log(`[PvP Matchmaking] 🤝 Đã ghép 2 tài khoản ONLINE (${roomExercise} · ${roomDurationSec}s): ${p1.username} VS ${p2.username} (Phòng: ${roomId})`);
        return res.json({
            matched: true,
            roomId,
            exercise: roomExercise,
            durationSec: roomDurationSec,
            opponent: p1
        });
    }

    // Nếu chưa có tài khoản thứ 2 cùng bài tập & thời gian, giữ trạng thái chờ trực tuyến
    if (existingSelf) {
        existingSelf.username = username;
        existingSelf.avatar = avatar || existingSelf.avatar;
        existingSelf.level = level || existingSelf.level;
        existingSelf.attackDamage = attackDamage || existingSelf.attackDamage;
        existingSelf.exercise = reqExercise;
        existingSelf.durationSec = reqDurationSec;
        existingSelf.lastSeen = now;
        existingSelf.matchedRoomId = null;
    } else {
        memoryDB.pvp_queue.push({
            clientKey,
            username,
            avatar: avatar || '🧑‍🎤',
            level: level || 1,
            attackDamage: attackDamage || 50,
            exercise: reqExercise,
            durationSec: reqDurationSec,
            joinedAt: now,
            lastSeen: now,
            matchedRoomId: null
        });
    }

    const otherModeWaiting = memoryDB.pvp_queue.find(
        q => (q.clientKey || q.username.toLowerCase()) !== clientKey &&
             !q.matchedRoomId &&
             (now - (q.lastSeen || q.joinedAt || 0)) <= 15000
    );
    const waitingHint = otherModeWaiting
        ? `${otherModeWaiting.username} đang tìm trận ở chế độ: ${otherModeWaiting.exercise} · ${otherModeWaiting.durationSec}s`
        : '';

    res.json({ matched: false, waitingHint });
});

// Kiểm tra trạng thái chờ ghép trận (kèm cập nhật nhịp tim trực tuyến lastSeen)
app.get('/api/pvp/queue/status', (req, res) => {
    const username = req.query.username || '';
    const deviceId = req.query.deviceId || '';
    if (!username && !deviceId) return res.json({ matched: false });
    const clientKey = (deviceId || username).toLowerCase();

    const now = Date.now();
    memoryDB.pvp_queue = memoryDB.pvp_queue.filter(q => {
        const lastActive = q.lastSeen || q.joinedAt || 0;
        if (q.matchedRoomId) return (now - lastActive) < 45000;
        return (now - lastActive) <= 15000;
    });

    const selfEntry = memoryDB.pvp_queue.find(q => (q.clientKey || q.username.toLowerCase()) === clientKey);
    if (selfEntry) {
        selfEntry.lastSeen = now;
        if (selfEntry.matchedRoomId && memoryDB.pvp_rooms[selfEntry.matchedRoomId]) {
            const room = memoryDB.pvp_rooms[selfEntry.matchedRoomId];
            const isP1 = (room.player1.clientKey || room.player1.username.toLowerCase()) === clientKey;
            const opp = isP1 ? room.player2 : room.player1;
            memoryDB.pvp_queue = memoryDB.pvp_queue.filter(q => (q.clientKey || q.username.toLowerCase()) !== clientKey);
            return res.json({
                matched: true,
                roomId: room.roomId,
                exercise: room.exercise,
                durationSec: room.durationSec,
                opponent: opp
            });
        }
    }

    const otherModeWaiting = memoryDB.pvp_queue.find(
        q => (q.clientKey || q.username.toLowerCase()) !== clientKey &&
             !q.matchedRoomId &&
             (now - (q.lastSeen || q.joinedAt || 0)) <= 15000
    );
    const waitingHint = otherModeWaiting
        ? `${otherModeWaiting.username} đang tìm trận ở chế độ: ${otherModeWaiting.exercise} · ${otherModeWaiting.durationSec}s`
        : '';

    res.json({ matched: false, waitingHint });
});

// Hủy chờ ghép trận
app.post('/api/pvp/queue/cancel', (req, res) => {
    const { deviceId, username } = req.body;
    const clientKey = (deviceId || username || '').toLowerCase();
    if (clientKey) {
        memoryDB.pvp_queue = memoryDB.pvp_queue.filter(
            q => (q.clientKey || q.username.toLowerCase()) !== clientKey &&
                 q.username.toLowerCase() !== (username || '').toLowerCase()
        );
    }
    res.json({ success: true });
});

// Đồng bộ điểm số, góc khớp và khung hình Video Call trong trận Solo 1v1
app.post('/api/pvp/room/sync', (req, res) => {
    const { roomId, deviceId, username, reps, score, angle, hint, frameBase64 } = req.body;
    if (!roomId) {
        return res.json({ matched: false });
    }
    const clientKey = (deviceId || username || '').toLowerCase();
    let room = memoryDB.pvp_rooms[roomId];
    if (!room) {
        room = {
            roomId,
            exercise: 'PUSHUP',
            durationSec: 30,
            player1: {
                clientKey,
                username: username || 'Player 1',
                avatar: '🧑‍🎤',
                level: 1,
                attackDamage: 50,
                reps: 0,
                score: 0,
                angle: 165,
                hint: 'Đang vào tư thế',
                frameBase64: null
            },
            player2: {
                clientKey: '',
                username: '',
                avatar: '🧑‍🎤',
                level: 1,
                attackDamage: 50,
                reps: 0,
                score: 0,
                angle: 165,
                hint: 'Đang vào tư thế',
                frameBase64: null
            },
            forfeitedBy: '',
            createdAt: Date.now()
        };
        memoryDB.pvp_rooms[roomId] = room;
    }

    const isP1 = (room.player1.clientKey || room.player1.username.toLowerCase()) === clientKey ||
                 room.player1.username.toLowerCase() === (username || '').toLowerCase();
    if (!isP1 && !room.player2.clientKey) {
        room.player2.clientKey = clientKey;
        room.player2.username = username || 'Đối Thủ';
    }
    const mySlot = isP1 ? room.player1 : room.player2;
    const oppSlot = isP1 ? room.player2 : room.player1;

    if (username) mySlot.username = username;
    if (typeof reps === 'number') mySlot.reps = Math.max(mySlot.reps || 0, reps);
    if (typeof score === 'number') mySlot.score = Math.max(mySlot.score || 0, score);
    if (typeof angle === 'number') mySlot.angle = angle;
    if (hint) mySlot.hint = hint;
    if (frameBase64) mySlot.frameBase64 = frameBase64;

    res.json({
        matched: true,
        roomId,
        forfeitedBy: room.forfeitedBy || '',
        opponent: oppSlot
    });
});

// Hủy/Rời trận đấu giữa chừng -> Dừng trận đấu ngay trên cả 2 thiết bị và thông báo kết quả
app.post('/api/pvp/room/forfeit', (req, res) => {
    const { roomId, deviceId, username, reps, score } = req.body;
    if (!roomId || !memoryDB.pvp_rooms[roomId]) {
        return res.json({ success: false });
    }
    const room = memoryDB.pvp_rooms[roomId];
    const clientKey = (deviceId || username || '').toLowerCase();
    const isP1 = (room.player1.clientKey || room.player1.username.toLowerCase()) === clientKey ||
                 room.player1.username.toLowerCase() === (username || '').toLowerCase();
    const mySlot = isP1 ? room.player1 : room.player2;
    const oppSlot = isP1 ? room.player2 : room.player1;

    if (typeof reps === 'number') mySlot.reps = Math.max(mySlot.reps || 0, reps);
    if (typeof score === 'number') mySlot.score = Math.max(mySlot.score || 0, score);
    if (!room.forfeitedBy) {
        room.forfeitedBy = username || mySlot.username || 'Đối Thủ';
        console.log(`[PvP Arena] 🏳️ ${room.forfeitedBy} đã hủy trận đấu giữa chừng (Phòng: ${roomId})`);
    }

    res.json({
        success: true,
        forfeitedBy: room.forfeitedBy,
        opponent: oppSlot
    });
});

app.post('/api/pvp/finish', async (req, res) => {
    const { player1Name, player2Name, exercise, durationSec, p1Reps, p1Score, p2Reps, p2Score, winnerName } = req.body;
    const match = {
        id: memoryDB.pvp_matches.length + 1,
        player1Name,
        player2Name,
        exercise,
        durationSec,
        p1Reps,
        p1Score,
        p2Reps,
        p2Score,
        winnerName,
        createdAt: new Date().toISOString()
    };
    memoryDB.pvp_matches.unshift(match);
    console.log(`[PvP Arena] ⚔️ Trận Solo ${exercise} (${durationSec}s): ${player1Name} (${p1Score}đ) vs ${player2Name} (${p2Score}đ) -> Thắng: ${winnerName}`);
    res.json({ success: true, match });
});

app.get('/api/pvp/history', (req, res) => {
    res.json({ success: true, matches: memoryDB.pvp_matches.slice(0, 20) });
});

// Tự động mở Public HTTPS Tunnel (localhost.run) và đăng ký lên kênh cấu hình để mọi điện thoại (kể cả bật VPN/4G) kết nối thẳng vào Server
const { spawn } = require('child_process');
const https = require('https');

function publishTunnelUrl(tunnelUrl) {
    try {
        const data = JSON.stringify({ tunnelUrl, ts: Date.now() });
        const req = https.request(
            'https://ntfy.sh/vigil_active_server_url_v4',
            {
                method: 'POST',
                rejectUnauthorized: false,
                headers: {
                    'Content-Type': 'application/json',
                    'Content-Length': Buffer.byteLength(data)
                }
            },
            (res) => { res.resume(); }
        );
        req.on('error', () => {});
        req.write(data);
        req.end();
    } catch (e) {}
}

function startPublicTunnel() {
    try {
        const sshProc = spawn('ssh', [
            '-T',
            '-o', 'StrictHostKeyChecking=no',
            '-o', 'ServerAliveInterval=30',
            '-o', 'ExitOnForwardFailure=yes',
            '-R', `80:127.0.0.1:${PORT}`,
            'nokey@localhost.run'
        ]);
        let publishedUrl = '';
        sshProc.stdout.on('data', (chunk) => {
            const text = chunk.toString();
            const match = text.match(/https:\/\/[a-z0-9-]+\.lhr\.life/);
            if (match && match[0] && match[0] !== publishedUrl) {
                publishedUrl = match[0];
                console.log(`🌍 Public HTTPS Tunnel cho mọi thiết bị (4G/VPN/Wi-Fi): ${publishedUrl}`);
                publishTunnelUrl(publishedUrl);
            }
        });
        sshProc.on('close', () => {
            setTimeout(startPublicTunnel, 5000);
        });
        sshProc.on('error', () => {});
    } catch (e) {}
}

// =========================================================================
// 14. PVP WEBSOCKET RELAY THỜI GIAN THỰC (/ws/pvp)
// =========================================================================
const pvpWsRooms = new Map(); // Map<roomId, Set<ws>>
const pvpWss = new WebSocketServer({ noServer: true });
const PVP_WS_MAX_BACKPRESSURE = 40 * 1024; // 40 KB

function getOrCreatePvpRoomSlot(roomId, deviceId, username) {
    const clientKey = (deviceId || username || '').toLowerCase();
    let room = memoryDB.pvp_rooms[roomId];
    if (!room) {
        room = {
            roomId,
            exercise: 'PUSHUP',
            durationSec: 30,
            player1: {
                clientKey,
                username: username || 'Player 1',
                avatar: '🧑‍🎤',
                level: 1,
                attackDamage: 50,
                reps: 0,
                score: 0,
                angle: 165,
                hint: 'Đang vào tư thế',
                frameBase64: null
            },
            player2: {
                clientKey: '',
                username: '',
                avatar: '🧑‍🎤',
                level: 1,
                attackDamage: 50,
                reps: 0,
                score: 0,
                angle: 165,
                hint: 'Đang vào tư thế',
                frameBase64: null
            },
            forfeitedBy: '',
            createdAt: Date.now()
        };
        memoryDB.pvp_rooms[roomId] = room;
    }

    const isP1 = (room.player1.clientKey || room.player1.username.toLowerCase()) === clientKey ||
                 (username && room.player1.username.toLowerCase() === username.toLowerCase());
    if (!isP1 && !room.player2.clientKey) {
        room.player2.clientKey = clientKey;
        room.player2.username = username || 'Đối Thủ';
    }
    const mySlot = isP1 ? room.player1 : room.player2;
    if (username) mySlot.username = username;
    return { room, mySlot };
}

pvpWss.on('connection', (ws, req, meta) => {
    const { roomId, deviceId, username } = meta;
    let roomSockets = pvpWsRooms.get(roomId);
    if (!roomSockets) {
        roomSockets = new Set();
        pvpWsRooms.set(roomId, roomSockets);
    }

    // Nếu cùng một deviceId kết nối lại sau khi rớt mạng thoáng qua, thay thế socket cũ
    if (deviceId) {
        for (const existing of roomSockets) {
            if (existing.pvpMeta && existing.pvpMeta.deviceId === deviceId) {
                existing.pvpReplaced = true;
                roomSockets.delete(existing);
                try { existing.terminate(); } catch (_) {}
            }
        }
    }

    // Mỗi phòng PvP tối đa 2 socket; client thứ 3 bị từ chối với mã 4001
    if (roomSockets.size >= 2) {
        ws.close(4001, 'Room full');
        return;
    }

    ws.pvpMeta = { roomId, deviceId, username };
    ws.isAlive = true;
    roomSockets.add(ws);
    getOrCreatePvpRoomSlot(roomId, deviceId, username);

    ws.on('pong', () => {
        ws.isAlive = true;
    });

    ws.on('message', (data, isBinary) => {
        ws.isAlive = true;

        if (!isBinary) {
            const text = typeof data === 'string' ? data : data.toString('utf8');
            let msg = null;
            try {
                msg = JSON.parse(text);
            } catch (_) {}

            // Gói ping đo RTT: server trả về pong ngay cho người gửi, không forward sang đối thủ
            if (msg && msg.t === 'ping') {
                if (ws.readyState === WebSocket.OPEN) {
                    ws.send(JSON.stringify({ t: 'pong', ts: msg.ts }));
                }
                return;
            }

            // Lưu trạng thái mới nhất vào memoryDB.pvp_rooms để các endpoint HTTP (/forfeit, /finish) luôn khớp
            if (msg && msg.t === 'state') {
                const { mySlot } = getOrCreatePvpRoomSlot(roomId, deviceId, username);
                if (typeof msg.reps === 'number') mySlot.reps = Math.max(mySlot.reps || 0, msg.reps);
                if (typeof msg.score === 'number') mySlot.score = Math.max(mySlot.score || 0, msg.score);
                if (typeof msg.angle === 'number') mySlot.angle = msg.angle;
                if (typeof msg.hint === 'string' && msg.hint) mySlot.hint = msg.hint;
            } else if (msg && msg.t === 'forfeit') {
                const { room, mySlot } = getOrCreatePvpRoomSlot(roomId, deviceId, username);
                if (!room.forfeitedBy) {
                    room.forfeitedBy = msg.by || username || mySlot.username || 'Đối Thủ';
                }
            }

            // Forward tin nhắn điều khiển/điểm số nguyên vẹn (không bao giờ drop tin nhắn text)
            const peers = pvpWsRooms.get(roomId);
            if (peers) {
                for (const peer of peers) {
                    if (peer !== ws && peer.readyState === WebSocket.OPEN) {
                        peer.send(data, { binary: false });
                    }
                }
            }
            return;
        }

        // Khung hình JPEG nhị phân: bỏ qua nếu socket đích đang nghẽn > 40 KB
        const peers = pvpWsRooms.get(roomId);
        if (peers) {
            for (const peer of peers) {
                if (peer !== ws && peer.readyState === WebSocket.OPEN) {
                    if (peer.bufferedAmount > PVP_WS_MAX_BACKPRESSURE) {
                        continue;
                    }
                    peer.send(data, { binary: true });
                }
            }
        }
    });

    ws.on('close', () => {
        if (ws.pvpReplaced) return;
        const peers = pvpWsRooms.get(roomId);
        if (peers) {
            peers.delete(ws);
            if (peers.size === 0) {
                pvpWsRooms.delete(roomId);
            } else {
                const peerLeftMsg = JSON.stringify({ t: 'peer_left' });
                for (const peer of peers) {
                    if (peer.readyState === WebSocket.OPEN) {
                        peer.send(peerLeftMsg, { binary: false });
                    }
                }
            }
        }
    });

    ws.on('error', () => {
        // Bỏ qua lỗi socket đột ngột để không làm sập tiến trình server
    });
});

// Heartbeat mỗi 15 giây: gửi khung ping chuẩn WebSocket và ngắt các socket đã chết
const pvpWsHeartbeat = setInterval(() => {
    for (const client of pvpWss.clients) {
        if (client.isAlive === false) {
            try { client.terminate(); } catch (_) {}
            continue;
        }
        client.isAlive = false;
        try { client.ping(); } catch (_) {}
    }
}, 15000);
pvpWss.on('close', () => clearInterval(pvpWsHeartbeat));

// Khởi động server
initDatabase().then(() => {
    const server = app.listen(PORT, '0.0.0.0', () => {
        console.log(`====================================================`);
        console.log(`🚀 Vigil Backend API đang chạy tại: http://localhost:${PORT}`);
        console.log(`⚡ PvP WebSocket Relay: ws://localhost:${PORT}/ws/pvp`);
        console.log(`📱 Từ Android Emulator gọi: http://10.0.2.2:${PORT}`);
        console.log(`🌐 Từ thiết bị thật cùng Wifi: http://192.168.1.152:${PORT}`);
        console.log(`====================================================`);
        startPublicTunnel();
    });

    // Nâng cấp kết nối HTTP -> WebSocket cho đường dẫn /ws/pvp
    server.on('upgrade', (req, socket, head) => {
        let parsedUrl;
        try {
            parsedUrl = new URL(req.url, `http://${req.headers.host || 'localhost'}`);
        } catch (_) {
            socket.destroy();
            return;
        }

        if (parsedUrl.pathname !== '/ws/pvp') {
            socket.destroy();
            return;
        }

        const roomId = (parsedUrl.searchParams.get('roomId') || '').trim();
        const deviceId = (parsedUrl.searchParams.get('deviceId') || '').trim();
        const username = (parsedUrl.searchParams.get('username') || '').trim();
        if (!roomId) {
            socket.write('HTTP/1.1 400 Bad Request\r\n\r\n');
            socket.destroy();
            return;
        }

        pvpWss.handleUpgrade(req, socket, head, (ws) => {
            pvpWss.emit('connection', ws, req, { roomId, deviceId, username });
        });
    });
});
