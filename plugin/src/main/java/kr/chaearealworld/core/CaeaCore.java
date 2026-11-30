package kr.chaearealworld.core;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.OfflinePlayer;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.sql.*;
import java.util.UUID;

public final class CaeaCore extends JavaPlugin {
    private Connection db;
    private static final long STARTING_CASH = 100_000L;
    private static final long COMPANY_FEE = 50_000L;

    @Override public void onEnable() {
        try {
            if (!getDataFolder().exists() && !getDataFolder().mkdirs()) throw new IllegalStateException("데이터 폴더 생성 실패");
            db = DriverManager.getConnection("jdbc:sqlite:" + new File(getDataFolder(), "economy.db").getAbsolutePath());
            try (Statement s = db.createStatement()) {
                s.executeUpdate("PRAGMA foreign_keys=ON");
                s.executeUpdate("CREATE TABLE IF NOT EXISTS accounts(uuid TEXT PRIMARY KEY,name TEXT NOT NULL,cash INTEGER NOT NULL DEFAULT 0,bank INTEGER NOT NULL DEFAULT 0,job TEXT NOT NULL DEFAULT '무직',credit INTEGER NOT NULL DEFAULT 500)");
                s.executeUpdate("CREATE TABLE IF NOT EXISTS companies(id INTEGER PRIMARY KEY AUTOINCREMENT,owner TEXT NOT NULL,name TEXT NOT NULL UNIQUE,balance INTEGER NOT NULL DEFAULT 0,created_at TEXT DEFAULT CURRENT_TIMESTAMP)");
                s.executeUpdate("CREATE TABLE IF NOT EXISTS employees(company_id INTEGER NOT NULL,uuid TEXT NOT NULL,role TEXT NOT NULL DEFAULT '직원',salary INTEGER NOT NULL DEFAULT 0,PRIMARY KEY(company_id,uuid))");
                s.executeUpdate("CREATE TABLE IF NOT EXISTS government(id INTEGER PRIMARY KEY CHECK(id=1),treasury INTEGER NOT NULL DEFAULT 0,tax_rate REAL NOT NULL DEFAULT 0.05)");
                s.executeUpdate("INSERT OR IGNORE INTO government(id,treasury,tax_rate) VALUES(1,0,0.05)");
                s.executeUpdate("CREATE TABLE IF NOT EXISTS loans(uuid TEXT PRIMARY KEY,principal INTEGER NOT NULL,remaining INTEGER NOT NULL,interest REAL NOT NULL,created_at TEXT DEFAULT CURRENT_TIMESTAMP)");
                s.executeUpdate("CREATE TABLE IF NOT EXISTS stocks(company_id INTEGER PRIMARY KEY,shares INTEGER NOT NULL,price INTEGER NOT NULL)");
                s.executeUpdate("CREATE TABLE IF NOT EXISTS portfolios(uuid TEXT NOT NULL,company_id INTEGER NOT NULL,shares INTEGER NOT NULL,PRIMARY KEY(uuid,company_id))");
                s.executeUpdate("CREATE TABLE IF NOT EXISTS properties(id INTEGER PRIMARY KEY AUTOINCREMENT,name TEXT NOT NULL UNIQUE,price INTEGER NOT NULL,owner TEXT)");
                s.executeUpdate("CREATE TABLE IF NOT EXISTS shop_items(id INTEGER PRIMARY KEY AUTOINCREMENT,seller TEXT NOT NULL,material TEXT NOT NULL,amount INTEGER NOT NULL,price INTEGER NOT NULL)");
                s.executeUpdate("CREATE TABLE IF NOT EXISTS ledger(id INTEGER PRIMARY KEY AUTOINCREMENT,uuid TEXT NOT NULL,kind TEXT NOT NULL,amount INTEGER NOT NULL,note TEXT,created_at TEXT DEFAULT CURRENT_TIMESTAMP)");
            }
            getLogger().info("CaeaCore DB ready; integrated modules enabled.");
        } catch (Exception e) {
            getLogger().severe("DB initialization failed: " + e.getMessage());
            getServer().getPluginManager().disablePlugin(this);
        }
    }

    @Override public void onDisable() {
        if (db != null) try { db.close(); } catch (SQLException e) { getLogger().warning(e.getMessage()); }
    }

    private void ensureAccount(Player p) throws SQLException {
        try (PreparedStatement ps=db.prepareStatement("INSERT OR IGNORE INTO accounts(uuid,name,cash,bank) VALUES(?,?,?,0)")) {
            ps.setString(1,p.getUniqueId().toString()); ps.setString(2,p.getName()); ps.setLong(3,STARTING_CASH); ps.executeUpdate();
        }
        try (PreparedStatement ps=db.prepareStatement("UPDATE accounts SET name=? WHERE uuid=?")) {
            ps.setString(1,p.getName()); ps.setString(2,p.getUniqueId().toString()); ps.executeUpdate();
        }
    }
    private long[] account(UUID id) throws SQLException {
        try(PreparedStatement ps=db.prepareStatement("SELECT cash,bank FROM accounts WHERE uuid=?")) {
            ps.setString(1,id.toString()); try(ResultSet rs=ps.executeQuery()) { return rs.next()?new long[]{rs.getLong(1),rs.getLong(2)}:new long[]{0,0}; }
        }
    }
    private boolean change(UUID id,String col,long delta) throws SQLException {
        if(!col.equals("cash")&&!col.equals("bank")) throw new IllegalArgumentException("column");
        try(PreparedStatement ps=db.prepareStatement("UPDATE accounts SET "+col+"="+col+"+? WHERE uuid=? AND "+col+"+?>=0")) {
            ps.setLong(1,delta); ps.setString(2,id.toString()); ps.setLong(3,delta); return ps.executeUpdate()==1;
        }
    }
    private boolean valid(String s) { try { return Long.parseLong(s)>0; } catch(Exception e) { return false; } }
    private long num(String s) { return Long.parseLong(s); }
    private void msg(CommandSender s,String t) { s.sendMessage(ChatColor.GOLD+"[Caea] "+ChatColor.WHITE+t); }
    private boolean player(CommandSender s) { if(s instanceof Player) return true; msg(s,"게임 내 플레이어만 사용할 수 있습니다."); return false; }
    private void log(UUID id,String kind,long amount,String note) throws SQLException {
        try(PreparedStatement ps=db.prepareStatement("INSERT INTO ledger(uuid,kind,amount,note) VALUES(?,?,?,?)")) {
            ps.setString(1,id.toString()); ps.setString(2,kind); ps.setLong(3,amount); ps.setString(4,note); ps.executeUpdate();
        }
    }
    private long companyId(UUID owner) throws SQLException {
        try(PreparedStatement ps=db.prepareStatement("SELECT id FROM companies WHERE owner=? ORDER BY id LIMIT 1")) {
            ps.setString(1,owner.toString()); try(ResultSet rs=ps.executeQuery()) { return rs.next()?rs.getLong(1):-1; }
        }
    }
    private boolean isOwner(long cid,UUID uuid) throws SQLException {
        try(PreparedStatement ps=db.prepareStatement("SELECT 1 FROM companies WHERE id=? AND owner=?")) {
            ps.setLong(1,cid); ps.setString(2,uuid.toString()); try(ResultSet rs=ps.executeQuery()) { return rs.next(); }
        }
    }

    @Override public boolean onCommand(CommandSender sender,Command command,String label,String[] args) {
        String c=command.getName().toLowerCase();
        try {
            if(c.equals("도움말")||c.equals("caea")) {
                msg(sender,"경제 /돈 /송금 /입금 /출금 /직업 /대출 /회사 /주식 /부동산 /상점 /세금 /기록");
                msg(sender,"관리자: /caeaadmin 국고지급|토지등록|상점정리");
                return true;
            }
            if(c.equals("돈")) {
                if(!player(sender)) return true; Player p=(Player)sender; ensureAccount(p); long[] a=account(p.getUniqueId());
                msg(p,"현금 "+fmt(a[0])+"원 | 은행 "+fmt(a[1])+"원 | 총자산 "+fmt(a[0]+a[1])+"원"); return true;
            }
            if(c.equals("송금")) {
                if(!player(sender)) return true; Player p=(Player)sender;
                if(args.length!=2||!valid(args[1])) { msg(p,"/송금 <플레이어> <금액>"); return true; }
                Player t=Bukkit.getPlayerExact(args[0]); long n=num(args[1]);
                if(t==null||t.equals(p)) { msg(p,"접속 중인 다른 플레이어를 지정하세요."); return true; }
                ensureAccount(p); ensureAccount(t);
                if(!change(p.getUniqueId(),"cash",-n)) { msg(p,"현금이 부족합니다."); return true; }
                if(!change(t.getUniqueId(),"cash",n)) { change(p.getUniqueId(),"cash",n); msg(p,"송금 실패"); return true; }
                log(p.getUniqueId(),"송금",-n,t.getName()); log(t.getUniqueId(),"수령",n,p.getName());
                msg(p,t.getName()+"에게 "+fmt(n)+"원 송금 완료"); msg(t,p.getName()+"에게 "+fmt(n)+"원 수령"); return true;
            }
            if(c.equals("입금")||c.equals("출금")) {
                if(!player(sender)) return true; Player p=(Player)sender;
                if(args.length!=1||!valid(args[0])) { msg(p,"/"+c+" <금액>"); return true; }
                ensureAccount(p); long n=num(args[0]); boolean dep=c.equals("입금");
                if(!change(p.getUniqueId(),dep?"cash":"bank",-n)||!change(p.getUniqueId(),dep?"bank":"cash",n)) {
                    // Restore if the first account leg succeeded but the second failed.
                    change(p.getUniqueId(),dep?"cash":"bank",n); msg(p,"잔액이 부족합니다."); return true;
                }
                log(p.getUniqueId(),c,n,"은행"); msg(p,fmt(n)+"원 "+c+" 완료"); return true;
            }
            if(c.equals("직업")) {
                if(!player(sender)) return true; Player p=(Player)sender; ensureAccount(p);
                if(args.length==0) { msg(p,"직업: 무직 / 광부 / 농부 / 어부 / 건축가 / 상인 / 경비원"); return true; }
                String job=String.join(" ",args);
                if(!java.util.Arrays.asList("무직","광부","농부","어부","건축가","상인","경비원").contains(job)) { msg(p,"존재하지 않는 직업입니다. /직업 으로 목록 확인"); return true; }
                try(PreparedStatement ps=db.prepareStatement("UPDATE accounts SET job=? WHERE uuid=?")) { ps.setString(1,job); ps.setString(2,p.getUniqueId().toString()); ps.executeUpdate(); }
                msg(p,"직업을 "+job+"(으)로 변경했습니다."); return true;
            }
            if(c.equals("대출")) {
                if(!player(sender)) return true; Player p=(Player)sender; ensureAccount(p);
                if(args.length==0||args[0].equals("정보")) {
                    try(PreparedStatement ps=db.prepareStatement("SELECT principal,remaining,interest FROM loans WHERE uuid=?")) {
                        ps.setString(1,p.getUniqueId().toString()); try(ResultSet rs=ps.executeQuery()) {
                            if(rs.next()) msg(p,"대출원금 "+fmt(rs.getLong(1))+"원 | 남은 원금 "+fmt(rs.getLong(2))+"원 | 이자 "+(rs.getDouble(3)*100)+"%");
                            else msg(p,"대출 없음. /대출 신청 <금액> | /대출 상환 <금액>");
                        }
                    } return true;
                }
                if(args.length==2&&args[0].equals("신청")&&valid(args[1])) {
                    long n=num(args[1]); if(n>1_000_000) { msg(p,"개발 서버 대출 한도는 1,000,000원입니다."); return true; }
                    try(PreparedStatement q=db.prepareStatement("SELECT 1 FROM loans WHERE uuid=?")) {
                        q.setString(1,p.getUniqueId().toString()); try(ResultSet rs=q.executeQuery()) { if(rs.next()) { msg(p,"기존 대출을 먼저 상환하세요."); return true; } }
                    }
                    try(PreparedStatement ps=db.prepareStatement("INSERT INTO loans(uuid,principal,remaining,interest) VALUES(?,?,?,0.05)")) {
                        ps.setString(1,p.getUniqueId().toString()); ps.setLong(2,n); ps.setLong(3,n); ps.executeUpdate();
                    }
                    change(p.getUniqueId(),"bank",n); log(p.getUniqueId(),"대출",n,"은행 대출"); msg(p,fmt(n)+"원 대출 승인. 이자율 5%"); return true;
                }
                if(args.length==2&&args[0].equals("상환")&&valid(args[1])) {
                    long n=num(args[1]); long rem;
                    try(PreparedStatement ps=db.prepareStatement("SELECT remaining FROM loans WHERE uuid=?")) {
                        ps.setString(1,p.getUniqueId().toString()); try(ResultSet rs=ps.executeQuery()) { if(!rs.next()) { msg(p,"대출이 없습니다."); return true; } rem=rs.getLong(1); }
                    }
                    if(n>rem) n=rem;
                    if(!change(p.getUniqueId(),"bank",-n)) { msg(p,"은행 잔액이 부족합니다."); return true; }
                    if(n==rem) try(PreparedStatement ps=db.prepareStatement("DELETE FROM loans WHERE uuid=?")) { ps.setString(1,p.getUniqueId().toString()); ps.executeUpdate(); }
                    else try(PreparedStatement ps=db.prepareStatement("UPDATE loans SET remaining=remaining-? WHERE uuid=?")) { ps.setLong(1,n); ps.setString(2,p.getUniqueId().toString()); ps.executeUpdate(); }
                    log(p.getUniqueId(),"대출상환",-n,"대출 상환"); msg(p,fmt(n)+"원 상환 완료"); return true;
                }
                msg(p,"/대출 신청 <금액> | /대출 상환 <금액> | /대출 정보"); return true;
            }
            if(c.equals("회사")) {
                if(!player(sender)) return true; Player p=(Player)sender; ensureAccount(p);
                if(args.length>=2&&args[0].equals("설립")) {
                    String name=String.join(" ",java.util.Arrays.copyOfRange(args,1,args.length)).trim();
                    if(name.length()<2||name.length()>24) { msg(p,"회사 이름은 2~24자"); return true; }
                    if(companyId(p.getUniqueId())!=-1) { msg(p,"이미 회사를 소유하고 있습니다."); return true; }
                    if(!change(p.getUniqueId(),"cash",-COMPANY_FEE)) { msg(p,"설립 비용 50,000원이 필요합니다."); return true; }
                    try(PreparedStatement ps=db.prepareStatement("INSERT INTO companies(owner,name,balance) VALUES(?,?,0)")) {
                        ps.setString(1,p.getUniqueId().toString()); ps.setString(2,name); ps.executeUpdate();
                    } catch(SQLException e) { change(p.getUniqueId(),"cash",COMPANY_FEE); msg(p,"중복된 회사 이름입니다."); return true; }
                    msg(p,name+" 회사 설립 완료"); return true;
                }
                long cid=companyId(p.getUniqueId());
                if(args.length==1&&args[0].equals("정보")) {
                    if(cid<0) { msg(p,"소유한 회사가 없습니다."); return true; }
                    try(PreparedStatement ps=db.prepareStatement("SELECT name,balance FROM companies WHERE id=?")) {
                        ps.setLong(1,cid); try(ResultSet rs=ps.executeQuery()) { if(rs.next()) msg(p,"회사 "+rs.getString(1)+" | 자금 "+fmt(rs.getLong(2))+"원"); }
                    } return true;
                }
                if(args.length==3&&args[0].equals("고용")&&valid(args[2])) {
                    if(cid<0) { msg(p,"회사 소유자만 고용할 수 있습니다."); return true; }
                    Player target=Bukkit.getPlayerExact(args[1]); long salary=num(args[2]);
                    if(target==null||salary>1_000_000) { msg(p,"접속 중인 플레이어와 급여(최대 1,000,000)를 입력하세요."); return true; }
                    try(PreparedStatement ps=db.prepareStatement("INSERT OR REPLACE INTO employees(company_id,uuid,role,salary) VALUES(?,?, '직원',?)")) {
                        ps.setLong(1,cid); ps.setString(2,target.getUniqueId().toString()); ps.setLong(3,salary); ps.executeUpdate();
                    } msg(p,target.getName()+" 고용 완료. 급여 "+fmt(salary)+"원"); msg(target,"회사에 고용되었습니다."); return true;
                }
                if(args.length==2&&args[0].equals("해고")) {
                    if(cid<0) { msg(p,"회사 소유자만 해고할 수 있습니다."); return true; }
                    OfflinePlayer target=Bukkit.getOfflinePlayer(args[1]);
                    try(PreparedStatement ps=db.prepareStatement("DELETE FROM employees WHERE company_id=? AND uuid=?")) {
                        ps.setLong(1,cid); ps.setString(2,target.getUniqueId().toString()); msg(p,ps.executeUpdate()>0?"직원 해고 완료":"직원을 찾지 못했습니다.");
                    } return true;
                }
                if(args.length==1&&args[0].equals("직원")) {
                    if(cid<0) { msg(p,"소유한 회사가 없습니다."); return true; }
                    try(PreparedStatement ps=db.prepareStatement("SELECT a.name,e.salary FROM employees e JOIN accounts a ON a.uuid=e.uuid WHERE e.company_id=?")) {
                        ps.setLong(1,cid); try(ResultSet rs=ps.executeQuery()) { while(rs.next()) msg(p,rs.getString(1)+" | 급여 "+fmt(rs.getLong(2))+"원"); }
                    } return true;
                }
                if(args.length==1&&args[0].equals("급여")) {
                    if(cid<0) { msg(p,"소유한 회사가 없습니다."); return true; }
                    int count=0;
                    try(PreparedStatement ps=db.prepareStatement("SELECT uuid,salary FROM employees WHERE company_id=?")) {
                        ps.setLong(1,cid); try(ResultSet rs=ps.executeQuery()) {
                            while(rs.next()) { UUID id=UUID.fromString(rs.getString(1)); long salary=rs.getLong(2);
                                try(PreparedStatement q=db.prepareStatement("UPDATE companies SET balance=balance-? WHERE id=? AND balance>=?")) {
                                    q.setLong(1,salary); q.setLong(2,cid); q.setLong(3,salary);
                                    if(q.executeUpdate()==1) { change(id,"bank",salary); count++; }
                                }
                            }
                        }
                    } msg(p,"급여 지급 완료: "+count+"명"); return true;
                }
                msg(p,"/회사 설립 <이름> | 정보 | 고용 <닉네임> <급여> | 해고 <닉네임> | 직원 | 급여"); return true;
            }
            if(c.equals("주식")) {
                if(!player(sender)) return true; Player p=(Player)sender; ensureAccount(p);
                if(args.length==0||args[0].equals("시세")) {
                    try(Statement s=db.createStatement(); ResultSet rs=s.executeQuery("SELECT c.name,st.price,st.shares FROM stocks st JOIN companies c ON c.id=st.company_id")) {
                        boolean any=false; while(rs.next()) { any=true; msg(p,rs.getString(1)+" | 주가 "+fmt(rs.getLong(2))+"원 | 발행 "+rs.getInt(3)+"주"); }
                        if(!any) msg(p,"상장된 회사가 없습니다. 회사 대표가 /주식 상장 <주식수> 사용");
                    } return true;
                }
                long cid=companyId(p.getUniqueId());
                if(args.length==2&&args[0].equals("상장")&&valid(args[1])) {
                    if(cid<0) { msg(p,"회사 대표만 상장할 수 있습니다."); return true; }
                    int shares=(int)Math.min(1_000_000,num(args[1]));
                    try(PreparedStatement ps=db.prepareStatement("INSERT INTO stocks(company_id,shares,price) VALUES(?,?,1000)")) {
                        ps.setLong(1,cid); ps.setInt(2,shares); ps.executeUpdate();
                    } catch(SQLException e) { msg(p,"이미 상장된 회사입니다."); return true; }
                    msg(p,"주식시장 상장 완료. 초기 주가 1,000원"); return true;
                }
                if(args.length==3&&(args[0].equals("매수")||args[0].equals("매도"))&&valid(args[2])) {
                    String company=args[1]; int qty=(int)Math.min(100_000,num(args[2])); long stockId,price;
                    try(PreparedStatement ps=db.prepareStatement("SELECT st.company_id,st.price FROM stocks st JOIN companies c ON c.id=st.company_id WHERE c.name=?")) {
                        ps.setString(1,company); try(ResultSet rs=ps.executeQuery()) { if(!rs.next()) { msg(p,"상장 회사를 찾을 수 없습니다."); return true; } stockId=rs.getLong(1); price=rs.getLong(2); }
                    }
                    long total=Math.multiplyExact(price,qty);
                    if(args[0].equals("매수")) {
                        if(!change(p.getUniqueId(),"bank",-total)) { msg(p,"은행 잔액이 부족합니다."); return true; }
                        try(PreparedStatement ps=db.prepareStatement("INSERT INTO portfolios(uuid,company_id,shares) VALUES(?,?,?) ON CONFLICT(uuid,company_id) DO UPDATE SET shares=shares+excluded.shares")) {
                            ps.setString(1,p.getUniqueId().toString()); ps.setLong(2,stockId); ps.setInt(3,qty); ps.executeUpdate();
                        }
                    } else {
                        try(PreparedStatement ps=db.prepareStatement("UPDATE portfolios SET shares=shares-? WHERE uuid=? AND company_id=? AND shares>=?")) {
                            ps.setInt(1,qty); ps.setString(2,p.getUniqueId().toString()); ps.setLong(3,stockId); ps.setInt(4,qty);
                            if(ps.executeUpdate()!=1) { msg(p,"보유 주식이 부족합니다."); return true; }
                        }
                        change(p.getUniqueId(),"bank",total);
                    }
                    log(p.getUniqueId(),"주식"+args[0],args[0].equals("매수")?-total:total,company+" "+qty+"주");
                    msg(p,company+" "+qty+"주 "+args[0]+" 완료. 거래액 "+fmt(total)+"원"); return true;
                }
                if(args.length==1&&args[0].equals("내역")) {
                    try(PreparedStatement ps=db.prepareStatement("SELECT c.name,p.shares FROM portfolios p JOIN companies c ON c.id=p.company_id WHERE p.uuid=?")) {
                        ps.setString(1,p.getUniqueId().toString()); try(ResultSet rs=ps.executeQuery()) { while(rs.next()) msg(p,rs.getString(1)+" "+rs.getInt(2)+"주"); }
                    } return true;
                }
                msg(p,"/주식 시세 | 상장 <주식수> | 매수 <회사명> <수량> | 매도 <회사명> <수량> | 내역"); return true;
            }
            if(c.equals("부동산")) {
                if(!player(sender)) return true; Player p=(Player)sender; ensureAccount(p);
                if(args.length==0||args[0].equals("목록")) {
                    try(Statement s=db.createStatement(); ResultSet rs=s.executeQuery("SELECT name,price,owner FROM properties")) {
                        boolean any=false; while(rs.next()) { any=true; msg(p,rs.getString(1)+" | "+fmt(rs.getLong(2))+"원 | "+(rs.getString(3)==null?"매물":"판매완료")); }
                        if(!any) msg(p,"등록된 부동산이 없습니다.");
                    } return true;
                }
                if(args.length>=2&&args[0].equals("구매")) {
                    String name=String.join(" ",java.util.Arrays.copyOfRange(args,1,args.length)); long price;
                    try(PreparedStatement ps=db.prepareStatement("SELECT price FROM properties WHERE name=? AND owner IS NULL")) {
                        ps.setString(1,name); try(ResultSet rs=ps.executeQuery()) { if(!rs.next()) { msg(p,"구매 가능한 매물이 없습니다."); return true; } price=rs.getLong(1); }
                    }
                    if(!change(p.getUniqueId(),"bank",-price)) { msg(p,"은행 잔액이 부족합니다."); return true; }
                    try(PreparedStatement ps=db.prepareStatement("UPDATE properties SET owner=? WHERE name=? AND owner IS NULL")) {
                        ps.setString(1,p.getUniqueId().toString()); ps.setString(2,name);
                        if(ps.executeUpdate()!=1) { change(p.getUniqueId(),"bank",price); msg(p,"다른 사용자가 먼저 구매했습니다."); return true; }
                    }
                    msg(p,name+" 부동산 구매 완료"); return true;
                }
                msg(p,"/부동산 목록 | 구매 <매물명> (관리자 등록: /caeaadmin 토지등록 <이름> <가격>)"); return true;
            }
            if(c.equals("상점")) {
                if(!player(sender)) return true; Player p=(Player)sender; ensureAccount(p);
                if(args.length==0||args[0].equals("목록")) {
                    try(Statement s=db.createStatement(); ResultSet rs=s.executeQuery("SELECT id,material,amount,price FROM shop_items ORDER BY id DESC LIMIT 30")) {
                        boolean any=false; while(rs.next()) { any=true; msg(p,"#"+rs.getInt(1)+" "+rs.getString(2)+" x"+rs.getInt(3)+" | "+fmt(rs.getLong(4))+"원"); }
                        if(!any) msg(p,"등록된 상점 상품이 없습니다.");
                    } return true;
                }
                if(args.length==2&&args[0].equals("등록")&&valid(args[1])) {
                    int amount=(int)Math.min(64,num(args[1])); if(p.getInventory().getItemInMainHand().getType().isAir()) { msg(p,"손에 판매할 아이템을 들어주세요."); return true; }
                    String mat=p.getInventory().getItemInMainHand().getType().name();
                    ItemStack hand=p.getInventory().getItemInMainHand();
                    if(hand.getType().isAir()) { msg(p,"판매할 아이템을 손에 들어주세요."); return true; }
                    long price=num(args[1]); if(price>1_000_000_000L) { msg(p,"상품 가격 상한은 10억 원입니다."); return true; }
                    String mat=hand.getType().name(); int qty=hand.getAmount();
                    try(PreparedStatement ps=db.prepareStatement("INSERT INTO shop_items(seller,material,amount,price) VALUES(?,?,?,?)")) {
                        ps.setString(1,p.getUniqueId().toString()); ps.setString(2,mat); ps.setInt(3,qty); ps.setLong(4,price); ps.executeUpdate();
                    }
                    p.getInventory().setItemInMainHand(null);
                    msg(p,mat+" x"+qty+" 상품 등록 완료. 판매 대금 "+fmt(price)+"원"); return true;
                }
                if(args.length==2&&args[0].equals("구매")&&valid(args[1])) {
                    int id=(int)num(args[1]); String material; int qty; long price; UUID seller;
                    try(PreparedStatement ps=db.prepareStatement("SELECT seller,material,amount,price FROM shop_items WHERE id=?")) {
                        ps.setInt(1,id); try(ResultSet rs=ps.executeQuery()) { if(!rs.next()) { msg(p,"상품을 찾을 수 없습니다."); return true; } seller=UUID.fromString(rs.getString(1)); material=rs.getString(2); qty=rs.getInt(3); price=rs.getLong(4); }
                    }
                    if(seller.equals(p.getUniqueId())) { msg(p,"자신의 상품은 구매할 수 없습니다."); return true; }
                    if(!change(p.getUniqueId(),"cash",-price)) { msg(p,"현금이 부족합니다."); return true; }
                    try(PreparedStatement ps=db.prepareStatement("DELETE FROM shop_items WHERE id=?")) {
                        ps.setInt(1,id);
                        if(ps.executeUpdate()!=1) { change(p.getUniqueId(),"cash",price); msg(p,"상품이 이미 판매되었습니다."); return true; }
                    }
                    Material type=Material.matchMaterial(material);
                    if(type==null) { change(p.getUniqueId(),"cash",price); msg(p,"상품 데이터 오류로 구매가 취소되었습니다."); return true; }
                    ItemStack reward=new ItemStack(type,qty);
                    java.util.Map<Integer,ItemStack> leftovers=p.getInventory().addItem(reward);
                    for(ItemStack leftover:leftovers.values()) p.getWorld().dropItemNaturally(p.getLocation(),leftover);
                    try(PreparedStatement ps=db.prepareStatement("UPDATE accounts SET bank=bank+? WHERE uuid=?")) {
                        ps.setLong(1,price); ps.setString(2,seller.toString()); ps.executeUpdate();
                    }
                    log(p.getUniqueId(),"상점구매",-price,"상품 #"+id);
                    msg(p,"구매 완료: "+material+" x"+qty+" | "+fmt(price)+"원"); return true;
                }
                msg(p,"/상점 목록 | 구매 <상품번호> | 등록은 다음 버전에서 활성화"); return true;
            }
            if(c.equals("세금")) {
                if(args.length==2&&args[0].equals("설정")&&sender.hasPermission("caeacore.admin")) {
                    double rate; try { rate=Double.parseDouble(args[1]); } catch(Exception e) { msg(sender,"세율 0~50 입력"); return true; }
                    if(rate<0||rate>50) { msg(sender,"세율 범위는 0~50"); return true; }
                    try(PreparedStatement ps=db.prepareStatement("UPDATE government SET tax_rate=? WHERE id=1")) { ps.setDouble(1,rate/100); ps.executeUpdate(); }
                    msg(sender,"세율 "+rate+"% 설정 완료"); return true;
                }
                try(Statement s=db.createStatement(); ResultSet rs=s.executeQuery("SELECT treasury,tax_rate FROM government WHERE id=1")) {
                    if(rs.next()) msg(sender,"국고 "+fmt(rs.getLong(1))+"원 | 세율 "+(rs.getDouble(2)*100)+"%");
                } return true;
            }
            if(c.equals("기록")) {
                if(!player(sender)) return true; Player p=(Player)sender; ensureAccount(p);
                try(PreparedStatement ps=db.prepareStatement("SELECT kind,amount,note,created_at FROM ledger WHERE uuid=? ORDER BY id DESC LIMIT 10")) {
                    ps.setString(1,p.getUniqueId().toString()); try(ResultSet rs=ps.executeQuery()) {
                        boolean any=false; while(rs.next()) { any=true; msg(p,rs.getString(1)+" "+fmt(rs.getLong(2))+"원 | "+rs.getString(3)+" | "+rs.getString(4)); }
                        if(!any) msg(p,"거래 기록이 없습니다.");
                    }
                } return true;
            }
            if(c.equals("caeaadmin")) {
                if(!sender.hasPermission("caeacore.admin")) { msg(sender,"관리자 권한이 필요합니다."); return true; }
                if(args.length==3&&args[0].equals("토지등록")&&valid(args[2])) {
                    String name=args[1]; try(PreparedStatement ps=db.prepareStatement("INSERT INTO properties(name,price) VALUES(?,?)")) {
                        ps.setString(1,name); ps.setLong(2,num(args[2])); ps.executeUpdate();
                    } catch(SQLException e) { msg(sender,"중복된 매물명입니다."); return true; }
                    msg(sender,"부동산 등록 완료: "+name); return true;
                }
                if(args.length==3&&args[0].equals("국고지급")&&valid(args[2])) {
                    Player target=Bukkit.getPlayerExact(args[1]); if(target==null) { msg(sender,"대상 플레이어가 접속 중이어야 합니다."); return true; }
                    ensureAccount(target); long n=num(args[2]); change(target.getUniqueId(),"bank",n);
                    msg(sender,target.getName()+"에게 "+fmt(n)+"원 지급"); msg(target,"정부 보조금 "+fmt(n)+"원 지급"); return true;
                }
                msg(sender,"/caeaadmin 토지등록 <이름> <가격> | 국고지급 <닉네임> <금액>"); return true;
            }
        } catch(SQLException|ArithmeticException e) {
            getLogger().severe("Command error: "+e.getMessage()); msg(sender,"데이터 처리 오류. 서버 로그를 확인하세요."); return true;
        }
        return false;
    }
    private String fmt(long n) { return String.format("%,d",n); }
}
