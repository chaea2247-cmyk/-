package kr.chaearealworld.core;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.OfflinePlayer;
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

    @Override public void onEnable() {
        try {
            if (!getDataFolder().exists() && !getDataFolder().mkdirs()) throw new IllegalStateException("데이터 폴더 생성 실패");
            File file = new File(getDataFolder(), "economy.db");
            db = DriverManager.getConnection("jdbc:sqlite:" + file.getAbsolutePath());
            try (Statement s = db.createStatement()) {
                s.executeUpdate("CREATE TABLE IF NOT EXISTS accounts (uuid TEXT PRIMARY KEY, name TEXT NOT NULL, cash INTEGER NOT NULL DEFAULT 0, bank INTEGER NOT NULL DEFAULT 0)");
                s.executeUpdate("CREATE TABLE IF NOT EXISTS companies (id INTEGER PRIMARY KEY AUTOINCREMENT, owner TEXT NOT NULL, name TEXT NOT NULL UNIQUE, balance INTEGER NOT NULL DEFAULT 0, created_at TEXT DEFAULT CURRENT_TIMESTAMP)");
                s.executeUpdate("CREATE TABLE IF NOT EXISTS government (id INTEGER PRIMARY KEY CHECK(id=1), treasury INTEGER NOT NULL DEFAULT 0, tax_rate REAL NOT NULL DEFAULT 0.05)");
                s.executeUpdate("INSERT OR IGNORE INTO government(id,treasury,tax_rate) VALUES(1,0,0.05)");
            }
            getLogger().info("SQLite 경제 데이터베이스 연결 완료");
        } catch (Exception e) {
            getLogger().severe("데이터베이스 초기화 실패: " + e.getMessage());
            getServer().getPluginManager().disablePlugin(this);
            return;
        }
        getLogger().info("CaeaCore 0.1.0 활성화 완료");
    }

    @Override public void onDisable() {
        if (db != null) try { db.close(); } catch (SQLException e) { getLogger().warning(e.getMessage()); }
    }

    private void ensureAccount(Player p) throws SQLException {
        try (PreparedStatement ps = db.prepareStatement("INSERT OR IGNORE INTO accounts(uuid,name,cash,bank) VALUES(?,?,?,0)")) {
            ps.setString(1, p.getUniqueId().toString()); ps.setString(2, p.getName()); ps.setLong(3, STARTING_CASH); ps.executeUpdate();
        }
        try (PreparedStatement ps = db.prepareStatement("UPDATE accounts SET name=? WHERE uuid=?")) {
            ps.setString(1,p.getName()); ps.setString(2,p.getUniqueId().toString()); ps.executeUpdate();
        }
    }

    private long[] account(UUID id) throws SQLException {
        try (PreparedStatement ps=db.prepareStatement("SELECT cash,bank FROM accounts WHERE uuid=?")) {
            ps.setString(1,id.toString()); try(ResultSet rs=ps.executeQuery()) { return rs.next()?new long[]{rs.getLong(1),rs.getLong(2)}:new long[]{0,0}; }
        }
    }

    private boolean changeBalance(UUID id, String column, long delta) throws SQLException {
        if (!column.equals("cash") && !column.equals("bank")) throw new IllegalArgumentException("invalid column");
        try (PreparedStatement ps=db.prepareStatement("UPDATE accounts SET "+column+"="+column+"+? WHERE uuid=? AND "+column+"+?>=0")) {
            ps.setLong(1,delta); ps.setString(2,id.toString()); ps.setLong(3,delta); return ps.executeUpdate()==1;
        }
    }

    private boolean validAmount(String raw) {
        try { return Long.parseLong(raw)>0; } catch(NumberFormatException e) { return false; }
    }
    private long amount(String raw) { return Long.parseLong(raw); }
    private void msg(CommandSender s,String text) { s.sendMessage(ChatColor.GOLD+"[Caea] "+ChatColor.WHITE+text); }

    @Override public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        String cmd=command.getName();
        try {
            if (cmd.equalsIgnoreCase("돈")) {
                if (!(sender instanceof Player p)) { msg(sender,"게임 내 플레이어만 사용할 수 있습니다."); return true; }
                ensureAccount(p); long[] a=account(p.getUniqueId());
                msg(p,"현금: "+String.format("%,d",a[0])+"원 | 은행: "+String.format("%,d",a[1])+"원 | 총자산: "+String.format("%,d",a[0]+a[1])+"원"); return true;
            }
            if (cmd.equalsIgnoreCase("송금")) {
                if (!(sender instanceof Player p)) { msg(sender,"게임 내 플레이어만 사용할 수 있습니다."); return true; }
                if(args.length!=2 || !validAmount(args[1])) { msg(p,"사용법: /송금 <플레이어> <금액>"); return true; }
                Player target=Bukkit.getPlayerExact(args[0]); long n=amount(args[1]);
                if(target==null || target.equals(p)) { msg(p,"접속 중인 다른 플레이어를 지정하세요."); return true; }
                ensureAccount(p); ensureAccount(target);
                if(!changeBalance(p.getUniqueId(),"cash",-n)) { msg(p,"현금이 부족합니다."); return true; }
                if(!changeBalance(target.getUniqueId(),"cash",n)) { changeBalance(p.getUniqueId(),"cash",n); msg(p,"송금 처리에 실패했습니다."); return true; }
                msg(p,target.getName()+"님에게 "+String.format("%,d",n)+"원을 송금했습니다."); msg(target,p.getName()+"님에게 "+String.format("%,d",n)+"원을 받았습니다."); return true;
            }
            if(cmd.equalsIgnoreCase("입금") || cmd.equalsIgnoreCase("출금")) {
                if(!(sender instanceof Player p)) { msg(sender,"게임 내 플레이어만 사용할 수 있습니다."); return true; }
                if(args.length!=1 || !validAmount(args[0])) { msg(p,"사용법: /"+cmd+" <금액>"); return true; }
                ensureAccount(p); long n=amount(args[0]); boolean deposit=cmd.equalsIgnoreCase("입금");
                if(!changeBalance(p.getUniqueId(),deposit?"cash":"bank",deposit?-n:n) || !changeBalance(p.getUniqueId(),deposit?"bank":"cash",deposit?n:-n)) {
                    // Undo a first-leg movement if the second leg fails.
                    changeBalance(p.getUniqueId(),deposit?"cash":"bank",deposit?n:-n);
                    msg(p,"잔액이 부족하거나 처리에 실패했습니다."); return true;
                }
                msg(p,String.format("%,d",n)+"원을 "+(deposit?"입금":"출금")+"했습니다."); return true;
            }
            if(cmd.equalsIgnoreCase("회사")) {
                if(!(sender instanceof Player p)) { msg(sender,"게임 내 플레이어만 사용할 수 있습니다."); return true; }
                ensureAccount(p);
                if(args.length>=2 && args[0].equalsIgnoreCase("설립")) {
                    String name=String.join(" ",java.util.Arrays.copyOfRange(args,1,args.length)).trim();
                    if(name.length()<2 || name.length()>24) { msg(p,"회사 이름은 2~24자로 입력하세요."); return true; }
                    if(!changeBalance(p.getUniqueId(),"cash",-50000)) { msg(p,"회사 설립 비용 50,000원이 필요합니다."); return true; }
                    try(PreparedStatement ps=db.prepareStatement("INSERT INTO companies(owner,name,balance) VALUES(?,?,0)")) {
                        ps.setString(1,p.getUniqueId().toString()); ps.setString(2,name); ps.executeUpdate();
                    } catch(SQLException e) { changeBalance(p.getUniqueId(),"cash",50000); msg(p,"이미 사용 중인 회사 이름이거나 설립에 실패했습니다."); return true; }
                    msg(p,"회사 '"+name+"' 설립 완료! 설립 비용 50,000원."); return true;
                }
                if(args.length==1 && args[0].equalsIgnoreCase("정보")) {
                    try(PreparedStatement ps=db.prepareStatement("SELECT name,balance FROM companies WHERE owner=? ORDER BY id DESC LIMIT 1")) {
                        ps.setString(1,p.getUniqueId().toString()); try(ResultSet rs=ps.executeQuery()) {
                            if(rs.next()) msg(p,"회사: "+rs.getString(1)+" | 회사 자금: "+String.format("%,d",rs.getLong(2))+"원");
                            else msg(p,"보유한 회사가 없습니다. /회사 설립 <이름>");
                        }
                    } return true;
                }
                msg(p,"사용법: /회사 설립 <이름> 또는 /회사 정보"); return true;
            }
            if(cmd.equalsIgnoreCase("세금")) {
                if(!sender.hasPermission("caeacore.admin")) { msg(sender,"관리자 권한이 필요합니다."); return true; }
                if(args.length==2 && args[0].equalsIgnoreCase("설정")) {
                    double rate;
                    try { rate=Double.parseDouble(args[1]); } catch(NumberFormatException e) { msg(sender,"세율은 0~50 사이 숫자(%)입니다."); return true; }
                    if(rate<0 || rate>50) { msg(sender,"세율은 0~50 사이여야 합니다."); return true; }
                    try(PreparedStatement ps=db.prepareStatement("UPDATE government SET tax_rate=? WHERE id=1")) { ps.setDouble(1,rate/100.0); ps.executeUpdate(); }
                    msg(sender,"세율을 "+rate+"%로 설정했습니다."); return true;
                }
                try(Statement s=db.createStatement(); ResultSet rs=s.executeQuery("SELECT treasury,tax_rate FROM government WHERE id=1")) {
                    if(rs.next()) msg(sender,"국고: "+String.format("%,d",rs.getLong(1))+"원 | 설정 세율: "+(rs.getDouble(2)*100)+"% | 변경: /세금 설정 <0~50>");
                } return true;
            }
        } catch(SQLException e) { getLogger().severe("명령 처리 오류: "+e.getMessage()); msg(sender,"데이터 처리 중 오류가 발생했습니다. 관리자에게 문의하세요."); return true; }
        return false;
    }
}
