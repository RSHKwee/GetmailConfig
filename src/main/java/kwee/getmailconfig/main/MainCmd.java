package kwee.getmailconfig.main;

import java.io.File;
import java.util.List;
import java.util.logging.Level;
import java.util.logging.Logger;

import kwee.getmailconfig.gui.GenerationService;
import kwee.getmailconfig.gui.GenerationService.CombinedMode;
import kwee.getmailconfig.gui.GenerationService.PerRowOptions;
import kwee.getmailconfig.library.AccountMigrator;
import kwee.getmailconfig.library.CancelledException;
import kwee.getmailconfig.library.GenerationListener;
import kwee.getmailconfig.library.MailCheckAndClean;
import kwee.getmailconfig.library.MailMover;
import kwee.library.FileUtils;
import kwee.logger.MyLogger;

public class MainCmd {
  private static final Logger LOGGER = MyLogger.getLogger();
  public static UserSetting m_param = new UserSetting();

  public static void main(String[] args) {
    String rootdir = String.join(File.separator, "D:", "Dev", "LocalGit",
        "GetmailConfig");
    String templDir = rootdir + File.separator + "templates";
    String dataDir = rootdir + File.separator + "data" + File.separator;
    String outputDirectory = rootdir + File.separator
        + String.join(File.separator, ".", "output_new");

    String dataXlsx = "GetmailData.xlsx";
    String templateNaam;

    boolean b_accountConfig = true;
    boolean b_aclConfig = true;
    boolean b_mailDirs = true;
    boolean b_mailMover = true;
    boolean b_mailCheck = true;
    boolean b_pwdConfig = true;
    boolean b_mbsyncConfig = true;
    boolean b_mbsyncTestConfig = true;
    boolean b_sslPwdConfig = true;
    boolean b_senderRelayConfig = true;

    GenerationListener listener = GenerationListener.NONE;
    String excelPad = dataDir + dataXlsx;
    File excelFile = new File(excelPad);
    File outDir = new File(outputDirectory);
    FileUtils.checkCreateDirectory(outputDirectory);

    if (b_accountConfig) {
      try {
        AccountMigrator mig = new AccountMigrator(excelFile, listener);
        mig.generateAccountFile(templDir, "imap-folder-tree.vm",
            outputDirectory, "summary.tree", false, listener);
      } catch (Exception e) {
        LOGGER.log(Level.INFO,
            "Fout bij genereren: summary.tree, " + e.getMessage());
        // e.printStackTrace();
      }
    }

    if (b_aclConfig) {
      try {
        AccountMigrator mig = new AccountMigrator(excelFile, listener);
        mig.generateAccountFile(templDir, "acl_dovecot.vm", outputDirectory,
            "doveAdmAcl.sh", true, listener);
      } catch (Exception e) {
        LOGGER.log(Level.INFO,
            "Fout bij genereren: acl_dovecot.vm, " + e.getMessage());
        // e.printStackTrace();
      }
    }

    if (b_pwdConfig) {
      try {
        PerRowOptions opts = new PerRowOptions(outDir);
        opts.subdirColumn = "Subdir";
        opts.prefixColumn = "Prefix";
        opts.extColumn = "NoExtensie";
        opts.defaultExt = "html";
        opts.allowEmptyExtension = true;
        opts.exposeRowNumber = false;

        File tmpl = new File(rootdir + File.separator + "templates"
            + File.separator + "Mbsync" + File.separator + "mbsyncPassw.vm");
        List<File> files = GenerationService.generatePerRow(tmpl, excelFile,
            opts, listener);
        LOGGER.log(Level.INFO, files.toString());
      } catch (Exception e) {
        LOGGER.log(Level.INFO, "Fout bij genereren: Mbsync, " + e.getMessage());
        // e.printStackTrace();
      }
    }

    if (b_mbsyncConfig) {
      try {
        File tmpl = new File(rootdir + File.separator + "templates"
            + File.separator + "Mbsync" + File.separator + "mbsync.vm");
        PerRowOptions opts = new PerRowOptions(null);
        opts.exposeColumnsAsVariables = true;
        opts.legacyVariableNames = true;
        GenerationService.generateCombinedPerRow(tmpl, excelFile,
            new File(outDir, ".mbsyncrc"), opts, listener);
      } catch (Exception e) {
        LOGGER.log(Level.INFO,
            "Fout bij genereren: .mbsyncrc, " + e.getMessage());
        // e.printStackTrace();
      }
    }

    if (b_mbsyncTestConfig) {
      try {
        File tmpl = new File(rootdir + File.separator + "templates"
            + File.separator + "Mbsync" + File.separator + "mbsyncTest.vm");
        PerRowOptions opts = new PerRowOptions(null);
        opts.exposeColumnsAsVariables = true;
        opts.legacyVariableNames = true;
        GenerationService.generateCombinedPerRow(tmpl, excelFile,
            new File(outDir, "test.mbsyncrc"), opts, listener);
      } catch (Exception e) {
        LOGGER.log(Level.INFO,
            "Fout bij genereren: test.mbsyncrc, " + e.getMessage());
        // e.printStackTrace();
      }
    }

    if (b_mailDirs) {
      try {
        File tmpl = new File(rootdir + File.separator + "templates"
            + File.separator + "maildirs.vm");
        PerRowOptions opts = new PerRowOptions(null);
        opts.exposeColumnsAsVariables = true;
        opts.legacyVariableNames = true;
        GenerationService.generateCombinedPerRow(tmpl, excelFile,
            new File(outDir, "maildirs.sh"), opts, listener);
      } catch (Exception e) {
        LOGGER.log(Level.INFO,
            "Fout bij genereren: maildirs.sh, " + e.getMessage());
        // e.printStackTrace();
      }
    }

    if (b_sslPwdConfig) {
      try {
        File tmpl = new File(rootdir + File.separator + "templates"
            + File.separator + "smtp" + File.separator + "sasl_passwd.vm");
        PerRowOptions opts = new PerRowOptions(null);
        opts.exposeColumnsAsVariables = true;
        opts.legacyVariableNames = true;
        GenerationService.generateCombinedPerRow(tmpl, excelFile,
            new File(outDir, "sasl_passwd"), opts, listener);
      } catch (Exception e) {
        LOGGER.log(Level.INFO,
            "Fout bij genereren: sasl_passwd, " + e.getMessage());
        // e.printStackTrace();
      }
    }

    if (b_senderRelayConfig) {
      try {
        File tmpl = new File(rootdir + File.separator + "templates"
            + File.separator + "smtp" + File.separator + "sender_relay.vm");
        PerRowOptions opts = new PerRowOptions(null);
        opts.exposeColumnsAsVariables = true;
        opts.legacyVariableNames = true;
        GenerationService.generateCombinedPerRow(tmpl, excelFile,
            new File(outDir, "sender_relay"), opts, listener);
      } catch (Exception e) {
        LOGGER.log(Level.INFO,
            "Fout bij genereren: sender_relay, " + e.getMessage());
        // \ e.printStackTrace();
      }
    }

    if (b_mailMover) {
      try {
        MailMover mover = new MailMover(excelPad, false);
        mover.checkPorviders();
      } catch (Exception e) {
        LOGGER.log(Level.INFO,
            "Fout bij genereren: MailMover, " + e.getMessage());
        // e.printStackTrace();
      }
    }
    if (b_mailCheck) {
      try {
        MailCheckAndClean mailCheck = new MailCheckAndClean(excelPad);
        mailCheck.checkPorviders();
      } catch (Exception e) {
        LOGGER.log(Level.INFO,
            "Fout bij genereren: MailCheckAndClean, " + e.getMessage());
        // e.printStackTrace();
      }
    }

    LOGGER.log(Level.INFO, "Klaar. ");
  }
}