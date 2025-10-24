package nic.dms.common.utils;

import nic.dms.common.constant.CommonConstant;
import resources.ApplicationConfig;

public class CommonUtils {

	private static final nic.org.apache.log4j.Logger LOGGER = nic.org.apache.log4j.Logger.getLogger(CommonUtils.class);

	public static String getFileUploadPath() {
		String fileUploadPath = "";
		try {
			fileUploadPath = System.getProperty("catalina.base") + new ApplicationConfig(ApplicationConfig.PROP_DMS_URL)
					.getProperties(ApplicationConfig.UPLOADED_FILE_PATH);
			return fileUploadPath;
		} catch (Exception e) {
			LOGGER.info(e.getMessage());
			return null;
		}
	}

	public static boolean isNullOrBlank(String strCheck) {
		if ((strCheck == null) || ("null".equalsIgnoreCase(strCheck))
				|| (CommonConstant.BLANK_STRING.equalsIgnoreCase(strCheck)) || (strCheck.trim().length() <= 0)) {
			return true;
		} else {
			return false;
		}
	}
}
