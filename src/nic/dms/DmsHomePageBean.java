package nic.dms;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import javax.faces.application.FacesMessage;
import javax.faces.bean.ManagedBean;
import javax.faces.bean.ViewScoped;
import javax.faces.context.ExternalContext;
import javax.faces.context.FacesContext;
import javax.faces.event.ValueChangeEvent;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpSession;

import org.apache.commons.httpclient.util.URIUtil;
import nic.org.apache.log4j.Logger;
import org.codehaus.jackson.map.ObjectMapper;
import org.primefaces.context.RequestContext;
import org.primefaces.event.FileUploadEvent;
import org.primefaces.model.UploadedFile;

import com.itextpdf.text.pdf.PdfReader;
import com.itextpdf.text.pdf.PdfSignatureAppearance;

import nic.dms.common.constant.CommonConstant;
import nic.dms.common.utils.CommonUtils;
import nic.dms.common.utils.JSFUtils;
import nic.dms.pojo.DmsDocument;
import nic.dms.pojo.DmsDocumentUpload;
import nic.dms.pojo.DmsFlag;
import nic.dms.pojo.DmsUpload;
import nic.dms.pojo.DocumentDetail;
import nic.dms.pojo.SubcategoryMasterData;
import nic.dms.pojo.TmEsign;
import nic.dms.pojo.reqestresponse.DmsRequest;
import nic.dms.pojo.reqestresponse.DoublesignPendingRecords;
import nic.esign.EsignRequest;
import nic.vahansms.VahanSMS;
import resources.ApplicationConfig;

@ManagedBean(name = "dmsHomePageBean")
@ViewScoped
public class DmsHomePageBean {
	private DmsUploadUtil dmsUploadUtil = new DmsUploadUtil();
	private DmsDocumentUpload dmsDocumentUpload;
	private String listOfDoc;
	// private boolean renderTable;
	private boolean docMerger;

	private Integer index;
	private Integer subCatId;

	private static final Logger LOGGER = Logger.getLogger(DmsHomePageBean.class);
	private String result = null;
	EsignRequest esignObj = new EsignRequest();
	private String esignDoc;
	private DmsRequest dmsRequest;
	private Boolean queryParam = true;
	private EsignUtil esignUtil = new EsignUtil();
	private Boolean enableConf = false;

	public DmsHomePageBean() {
		HttpServletRequest req = (HttpServletRequest) FacesContext.getCurrentInstance().getExternalContext()
				.getRequest();
		boolean isTestingEnviroment = Boolean.valueOf(new ApplicationConfig(ApplicationConfig.PROP_PAYMENT_MODE)
				.getProperties(ApplicationConfig.PROP_KEY_MODE_ISTESTING));

		if (req.getHeader("Referer") == null || req.getHeader("Referer").contains(CommonConstant.refererVds)
				|| req.getHeader("Referer").contains(CommonConstant.refererVcs)) {
			if (req.getSession().getAttribute("dmsdocupload") != null) {
				// req.getSession().removeAttribute("dmsdocupload");
			}
			if (req.getHeader("Referer") == null && !isTestingEnviroment) {
				ExternalContext ec = FacesContext.getCurrentInstance().getExternalContext();
				try {
					ec.redirect("/" + CommonConstant.refererVds + "/dms/ui/uploadDoc/access-denied.xhtml");
					return;
				} catch (IOException e) {
				}
			}
			try {
				ByteArrayOutputStream os = (ByteArrayOutputStream) req.getSession().getAttribute("bytestream");
				if (os != null) {
					os.close();
				}

				PdfReader reader = (PdfReader) req.getSession().getAttribute("reader");
				if (reader != null) {
					reader.close();
				}
			} catch (Exception e) {
				e.printStackTrace();
				LOGGER.info(e.getMessage());
			}

		} else {
			if (req.getSession().getAttribute("dmsdocupload") != null) {
				dmsDocumentUpload = (DmsDocumentUpload) req.getSession().getAttribute("dmsdocupload");
			}
			if (req.getParameter("status") == null || req.getParameter("status").equalsIgnoreCase("0")) {
				try {
					ByteArrayOutputStream os = (ByteArrayOutputStream) req.getSession().getAttribute("bytestream");
					if (os != null) {
						os.close();
					}
					PdfReader reader = (PdfReader) req.getSession().getAttribute("reader");
					if (reader != null) {
						reader.close();
					}
				} catch (Exception e) {
					LOGGER.error(e.getMessage());
				}
			}

		}
	}

	public void backToClient() {

		try {

			String encUrl = URIUtil.encodeQuery(dmsDocumentUpload.getDmsRequest().getClientReturnUrl());
			ExternalContext ec = FacesContext.getCurrentInstance().getExternalContext();
			javax.servlet.http.HttpServletResponse response = ((javax.servlet.http.HttpServletResponse) ec
					.getResponse());
			response.addHeader("Referer", "/vahandocumentsystem/dms/ui/uploadDoc/uploadDocument.xhtml");
			ec.redirect(encUrl);
		} catch (Exception e) {
			LOGGER.error(e.getMessage());
		}

	}

	public String getListOfDoc() {

		ObjectMapper mapper = new ObjectMapper();
		try {

			if (dmsDocumentUpload == null) {
				HttpServletRequest req = (HttpServletRequest) FacesContext.getCurrentInstance().getExternalContext()
						.getRequest();

				// if(req.getHeader("Referer") == null){
				// ExternalContext ec =
				// FacesContext.getCurrentInstance().getExternalContext();
				// ec.redirect(CommonConstant.getContextPath()+CommonConstant.errorFileUrl);
				// return null;
				// }
				String jsonData = null;
				if (req != null && req.getParameter("dmsRequest") != null) {
					dmsDocumentUpload = new DmsDocumentUpload();
					String data = req.getParameter("dmsRequest").trim();
					data = data.replace("%2b", "+");
					System.out.println(data);

					jsonData = DmsUploadUtil.decrypt(data, CommonConstant.TOKEN);
					if (jsonData != null) {
						ExternalContext extContext = FacesContext.getCurrentInstance().getExternalContext();

						queryParam = true;
						dmsRequest = mapper.readValue(jsonData, DmsRequest.class);
						// set the path of return esign response

						if (dmsRequest.getTmEsign() != null) {
							if (dmsRequest.getStateCd().equalsIgnoreCase("KA")) {
								// dmsRequest.getTmEsign().setEsignRespUrl(("http://localhost:8088/vahandocumentsystem/"
								// + CommonConstant.ESIGN_KA_RESP_URL).trim());
								dmsRequest.getTmEsign().setEsignRespUrl(
										(CommonConstant.getContextPath() + CommonConstant.ESIGN_KA_RESP_URL).trim());
							} else {
								dmsRequest.getTmEsign().setEsignRespUrl(
										(CommonConstant.getContextPath() + CommonConstant.ESIGN_RESP_URL).trim());
							}
							LOGGER.info("Esign not null ");
						}

						//
						dmsRequest.setClientReturnUrl(dmsRequest.getClientReturnUrl() + "?src=dms");
						dmsDocumentUpload.setDmsRequest(dmsRequest);
						if (CommonUtils.isNullOrBlank(dmsRequest.getAuthType())) {
							dmsRequest.setAuthType("M");
						}

						// get list of doc to upload from DMS
						DmsDocument dmsDocument = dmsUploadUtil.getListofDocToUploadOrUploaded(dmsRequest);
						dmsDocumentUpload.setDmsDocument(dmsDocument);

						// already uploaded list of documents
						if (CommonConstant.UPLOADED_DOC.equalsIgnoreCase(dmsRequest.getDocType())) {
							if (dmsDocumentUpload.getDmsDocument().getUploadedList() == null) {
								dmsDocumentUpload.setDocNotConfigure(true);
							} else {
								// set flag for uploaded docs and set it into
								// documentList
								dmsDocumentUpload.getDmsDocument()
										.setDocumentList(dmsUploadUtil.setFlag(dmsDocumentUpload));
							}
						}
						// Non-uploaded list of documents
						if (CommonConstant.NONUPLOADED_DOC.equalsIgnoreCase(dmsRequest.getDocType())) {
							if (dmsDocumentUpload.getDmsDocument().getNonUploadedList() == null) {
								dmsDocumentUpload.setDocNotConfigure(true);
							} else if (dmsDocumentUpload.getDmsDocument().getNonUploadedList().size() == 0) {
								dmsDocumentUpload.setDocUploaded(true);
							} else {
								dmsDocumentUpload.getDmsDocument()
										.setDocumentList(dmsUploadUtil.configureNonUploaded(dmsDocumentUpload));
							}
						}
						// both uploaded and non-uploaded list of documents
						if (CommonConstant.BOTH_DOC.equalsIgnoreCase(dmsRequest.getDocType())) {
							if (dmsDocumentUpload.getDmsDocument().getUploadedList() == null
									&& dmsDocumentUpload.getDmsDocument().getNonUploadedList() == null) {
								dmsDocumentUpload.setDocNotConfigure(true);
							} else {
								// copy both types of documents into
								// documentList, set flag and set it into
								// documentlist
								dmsDocumentUpload.getDmsDocument().setDocumentList(
										dmsUploadUtil.copyUploadedNonuploadedToDocumentList(dmsDocumentUpload));
							}
						}
						// second esign for already uploaded docs
						if (dmsRequest.getDse() && dmsRequest.getDss()) {
							List<DocumentDetail> dsDocumentList = new ArrayList<DocumentDetail>();
							for (DocumentDetail uploadDoc : dmsDocumentUpload.getDmsDocument().getDocumentList()) {
								if (dmsRequest.getDocDoubleSignStatus().get(uploadDoc.getCatId()) != null) {
									uploadDoc.getDmsUpload().setFileDoubleSign(true);
									uploadDoc.getDmsUpload()
											.setSignBtn(JSFUtils.getRelevantLangMsg("lebelname.esignBuyer"));
									dsDocumentList.add(uploadDoc);
								}
							}
							dmsDocumentUpload.getDmsDocument().setDocumentList(dsDocumentList);
						}
						for (DocumentDetail uploadDoc : dmsDocumentUpload.getDmsDocument().getDocumentList()) {
							uploadDoc.getDmsUpload().setDmsFlag(prepareFlag(uploadDoc.getDmsUpload()));
						}
					}
				} else {
					queryParam = false;
				}
			}

			return listOfDoc;
		} catch (Exception e) {
			e.printStackTrace();
			LOGGER.error(e.getMessage());
			return listOfDoc;
		}
	}

	public boolean matchPurCd(String purCode, String purCodeComaSeperated) {
		if (purCodeComaSeperated != null && purCode != null) {
			String[] purcodes2 = purCodeComaSeperated.split(",");
			for (String pc2 : purcodes2) {
				if (pc2.equalsIgnoreCase(purCode)) {
					return true;
				}
			}
		}
		return false;
	}

	public void selectSubDoc(ValueChangeEvent e) {
		subCatId = (Integer) e.getNewValue();
	}

	public void fileUploadListener(FileUploadEvent e) {
		index = (Integer) e.getComponent().getAttributes().get("indx");
		String filePath = CommonConstant.FILE_PATH;

		try {
			int countmultipleextension = 0;
			for (int i = 0; i < e.getFile().getFileName().length(); i++) {
				if (e.getFile().getFileName().charAt(i) == '.') {
					countmultipleextension++;
				}
			}
			if (countmultipleextension > 1 || (!JSFUtils.isAlphaNumericWithDot(e.getFile().getFileName()))) {
				showMessage(JSFUtils.getRelevantLangMsg("lebelname.invalidFileName"));
				return;
			}
			if (!JSFUtils.isExtensionValid(e.getFile().getContentType())) {
				showMessage(JSFUtils.getRelevantLangMsg("lebelname.allowedFileType"));
				return;
			}
			UploadedFile file = e.getFile();
			InputStream input = file.getInputstream();
			InputStream inputSign = file.getInputstream();
			String appNo = dmsDocumentUpload.getDmsDocument().getApplno();
			DocumentDetail document = dmsDocumentUpload.getDmsDocument().getDocumentList().get(index);
			SubcategoryMasterData subcategoryMasterData = document.getSubcategoryMasterData();
			if (subcategoryMasterData != null) {
				document.getSubcategoryMasterData().setSubCatId(subCatId);
			} else {
				subcategoryMasterData = new SubcategoryMasterData();
				subcategoryMasterData.setSubCatId(subCatId);
				document.setSubcategoryMasterData(subcategoryMasterData);
			}
			String catName = document.getCatName();
			String[] fileSplt = (file.getFileName()).split("\\.");
			String fileExt = fileSplt[fileSplt.length - 1];
			String fileName = (catName + appNo + "." + fileExt).replaceAll("\\s+", "");
			DmsUpload dmsUpload = document.getDmsUpload();
			dmsUpload.setFileName(fileName);
			dmsUpload.setSubCatId(subCatId);
			if (fileExt.equalsIgnoreCase(CommonConstant.DOC_TYPE_PDF)) {
				dmsUpload.setDocType(CommonConstant.DOC_TYPE_PDF);
			} else {
				dmsUpload.setDocType(CommonConstant.DOC_TYPE_NONPDF);
			}

			dmsUpload.setSelectedFileName(file.getFileName());
			dmsUpload.setIndex(index);

			File directory = new File(filePath);
			if (!directory.exists()) {
				Files.createDirectories(Paths.get(filePath));
			}
			Path path = new File(filePath, fileName).toPath();
			Files.deleteIfExists(path);
			Files.copy(input, path);

			dmsUpload.setFileSelect(true);
			// dmsUpload.setSelectOrder(1);

			dmsDocumentUpload.getDmsDocument().getDocumentList().get(index).setDmsUpload(dmsUpload);
			dmsDocumentUpload.getDmsDocument().getDocumentList().get(index).setSelectOrder(1);

			DmsUpload dmsUpld = dmsDocumentUpload.getDmsDocument().getDocumentList().get(index).getDmsUpload();
			dmsDocumentUpload.getDmsDocument().getDocumentList().get(index).getDmsUpload()
					.setDmsFlag(prepareFlag(dmsUpld));

		} catch (Exception ex) {
			LOGGER.error(ex.getMessage());
		}
		return;
	}

	public void prepareEsign() {

		HttpSession session = (HttpSession) FacesContext.getCurrentInstance().getExternalContext().getSession(false);
		PdfSignatureAppearance appearance;
		PdfReader reader = null;
		String hashDocument = null;
		TmEsign tmEsign = null;

		String filePath = CommonConstant.FILE_PATH;
		String sourceFileLoc = null;
		String signFileLoc = null;
		String signFileName = null;

		DocumentDetail document = null;
		boolean doubleSign = false;

		try {
			document = dmsDocumentUpload.getDmsDocument().getDocumentList().get(index);
			doubleSign = document.getDmsUpload().getFileDoubleSign();
			if (doubleSign) {
				String fileUrl = document.getDmsUpload().getDocUrl();
				String sourceFileName = (document.getCatName() + dmsDocumentUpload.getDmsDocument().getApplno()
						+ ".pdf").replaceAll("\\s+", "");
				sourceFileLoc = filePath + sourceFileName;

				signFileName = (document.getCatName() + dmsDocumentUpload.getDmsDocument().getApplno()
						+ "_buyer_signed.pdf").replaceAll("\\s+", "");
				signFileLoc = filePath + signFileName;
				dmsDocumentUpload.getDmsDocument().getDocumentList().get(index).getDmsUpload()
						.setFileName(signFileName);
				LOGGER.info("signFileName===1===" + signFileName);
				DmsUploadUtil.getFileFromDms(sourceFileLoc, fileUrl);

			} else {
				if (!document.getDmsUpload().getDocType().equalsIgnoreCase(CommonConstant.DOC_TYPE_PDF)) {
					document.getDmsUpload()
							.setFileName(dmsUploadUtil.imageToPdf(filePath, document.getDmsUpload().getFileName()));
				}
				String sourceFileName = document.getDmsUpload().getFileName();
				sourceFileLoc = filePath + sourceFileName;

				signFileName = (document.getCatName() + dmsDocumentUpload.getDmsDocument().getApplno() + "_signed.pdf")
						.replaceAll("\\s+", "");
				signFileLoc = filePath + signFileName;
				dmsDocumentUpload.getDmsDocument().getDocumentList().get(index).getDmsUpload()
						.setFileName(signFileName);
			}
		} catch (Exception e) {
			LOGGER.error(e.getMessage());
		}

		try {
			hashDocument = EsignUtil.getHashDocument(sourceFileLoc, doubleSign, session,
					dmsDocumentUpload.getDmsRequest());
			tmEsign = dmsDocumentUpload.getDmsRequest().getTmEsign();
			if (dmsDocumentUpload.getDmsRequest().getStateCd().equalsIgnoreCase("KA")) {
				result = esignUtil.generateEsignReq(hashDocument, tmEsign);

			} else {

				result = esignObj.eSignRequest(hashDocument, session, tmEsign, dmsDocumentUpload.getDmsRequest());
			}
			dmsDocumentUpload.setIndex(index);
			session.setAttribute("sourcefileloc", sourceFileLoc);
			session.setAttribute("signfileloc", signFileLoc);
			session.setAttribute("signfilename", signFileName);
			session.setAttribute("eSignRequest", result);
			session.setAttribute("dmsdocupload", dmsDocumentUpload);
			if (null != result && tmEsign != null) {
				session.setAttribute("esignUrl", tmEsign.getEsignUrl());
				session.setAttribute("reqparam", tmEsign.getReqEsignParamName());
				ExternalContext ec = FacesContext.getCurrentInstance().getExternalContext();
				if (dmsDocumentUpload.getDmsRequest().getStateCd().equalsIgnoreCase("KA")) {
					ec.redirect("/" + CommonConstant.refererVds + "/dms/ui/uploadDoc/eSignKAResponse.jsp");
				} else {
					ec.redirect("/" + CommonConstant.refererVds + "/dms/ui/uploadDoc/eSignReguest.jsp");
				}

			} else {
				LOGGER.info("Prepare esign Technical Error Contact to System Administrator");
			}

		} catch (Exception e) {
			e.printStackTrace();
			LOGGER.error(e.getMessage());
			LOGGER.info("error in ...." + e);
		}
	}

	public String getEsignDoc() {
		PdfSignatureAppearance appearance = null;
		ByteArrayOutputStream os = null;
		String sesTransId = "";
		String signFileLoc = null;
		Map map = null;
		try {

			HttpServletRequest req = (HttpServletRequest) FacesContext.getCurrentInstance().getExternalContext()
					.getRequest();
			if (req != null) {
				// if (req != null && req.getHeader("Referer") != null
				// &&
				// !req.getHeader("Referer").contains(CommonConstant.refererVds)
				// &&
				// !req.getHeader("Referer").contains(CommonConstant.refererVcs))
				// {

				String encString = req.getQueryString();
				if (null != encString) {
					map = EsignUtil.getMapData(encString);
					if (map.get("status") != null) {
						if (!map.get("status").toString().equals("-1") && !map.get("status").toString().equals("0")) {
							HttpSession session = req.getSession(false);
							if (session != null) {
								if (session.getAttribute("aspTxnID") != null) {
									sesTransId = session.getAttribute("aspTxnID").toString();
								}
								if (session.getAttribute("dmsdocupload") != null) {
									dmsDocumentUpload = (DmsDocumentUpload) session.getAttribute("dmsdocupload");
								}
								if (session.getAttribute("appearance") != null) {
									appearance = (PdfSignatureAppearance) session.getAttribute("appearance");
								}
								if (session.getAttribute("bytestream") != null) {
									os = (ByteArrayOutputStream) session.getAttribute("bytestream");
								}
								if (session.getAttribute("signfileloc") != null) {
									signFileLoc = session.getAttribute("signfileloc").toString();
								}

								if (map.get("data") != null) {
									// esign doc
									EsignUtil.signDoc(map, appearance, os, signFileLoc);

									index = dmsDocumentUpload.getIndex();
									String fileName = (String) session.getAttribute("signfilename");
									String signedFileUrl = CommonConstant.getContextPath()
											+ CommonConstant.signedFileUrl + "?filename=" + fileName;

									DmsUpload dmsUpload = dmsDocumentUpload.getDmsDocument().getDocumentList()
											.get(index).getDmsUpload();
									dmsUpload.setEsigned(true);
									dmsUpload.setSignedDocUrl(signedFileUrl);
									dmsUpload.setSignerName(EsignUtil.getSignerName(map));
									dmsUpload.setDmsFlag(prepareFlag(dmsUpload));
									dmsDocumentUpload.getDmsDocument().getDocumentList().get(index)
											.setDmsUpload(dmsUpload);

								}
							}
						} else {
							FacesMessage message = new FacesMessage(FacesMessage.SEVERITY_ERROR, "",
									JSFUtils.getRelevantLangMsg("lebelname.response.statusZero"));
							RequestContext.getCurrentInstance().showMessageInDialog(message);
						}
					}
				}
			}
			return esignDoc;
		} catch (Exception e) {
			LOGGER.error(e.getMessage());
		}
		return esignDoc;
	}

	public void uploadToDms() {

		if (!enableConf) {
			RequestContext.getCurrentInstance().update("userconf");
			RequestContext.getCurrentInstance().execute("PF('userconf').show()");
			return;
		}
		boolean status = dmsUploadUtil.uploadDocumentToDms(dmsDocumentUpload, index, CommonConstant.PENDING_UPLOAD);
		// prepareLocalFlag();
		if (status) {
			manageDoubleSignRec();
			dmsDocumentUpload.getDmsDocument().getDocumentList().get(index).getDmsUpload().setDisableUploadBtn(true);
			DmsFlag dmsFlag = prepareFlag(
					dmsDocumentUpload.getDmsDocument().getDocumentList().get(index).getDmsUpload());
			dmsDocumentUpload.getDmsDocument().getDocumentList().get(index).getDmsUpload().setDmsFlag(dmsFlag);
			setEnableConf(false);
			RequestContext.getCurrentInstance().execute("PF('userconf').hide()");
		}

	}

	public void updateToDms() {

		boolean status = dmsUploadUtil.updateDocumentToDms(dmsDocumentUpload, index, CommonConstant.UPDATE_UPLOAD);
		// prepareLocalFlag();
		if (status) {
			manageDoubleSignRec();
			dmsDocumentUpload.getDmsDocument().getDocumentList().get(index).getDmsUpload().setDisableUploadBtn(true);
			DmsFlag dmsFlag = prepareFlag(
					dmsDocumentUpload.getDmsDocument().getDocumentList().get(index).getDmsUpload());

			dmsDocumentUpload.getDmsDocument().getDocumentList().get(index).getDmsUpload().setDmsFlag(dmsFlag);
		}
	}

	private void manageDoubleSignRec() {
		dmsRequest = dmsDocumentUpload.getDmsRequest();
		DocumentDetail document = dmsDocumentUpload.getDmsDocument().getDocumentList().get(index);
		if (document.getDocUploaded() && dmsRequest.getDse() && dmsRequest.getDss()) {
			Map<Integer, List<String>> purDoc = dmsRequest.getPurDoc();
			for (String purCode : dmsRequest.getPurCd().split(",")) {
				List<String> docLst = purDoc.get(Integer.parseInt(purCode));
				if (docLst != null) {
					for (String doCcatId : docLst) {
						Boolean docDoubleSignStatus = dmsRequest.getDocDoubleSignStatus().get(doCcatId);
						if (document.getCatId().equalsIgnoreCase(doCcatId) && docDoubleSignStatus != null
								&& dmsRequest.getDocDoubleSignStatus().get(doCcatId)) {
							// TODO --Move data from t1 to t2

							DoublesignPendingRecords pendingRecords = new DoublesignPendingRecords();
							pendingRecords.setStateCd(dmsRequest.getStateCd());
							pendingRecords.setApplNo(dmsRequest.getApplNo());
							pendingRecords.setRegnNo(dmsRequest.getRegnNo());
							pendingRecords.setPurCd(purCode);
							pendingRecords.setDocCatid(document.getCatId());
							boolean status = dmsUploadUtil.moveDoublesignPendingHistory(pendingRecords,
									dmsRequest.getMoveDoublesignPendUrl());
							if (status) {
								boolean isTestingEnviroment = Boolean
										.valueOf(new ApplicationConfig(ApplicationConfig.PROP_PAYMENT_MODE)
												.getProperties(ApplicationConfig.PROP_KEY_MODE_ISTESTING));
								if (!isTestingEnviroment) {
									if (!CommonUtils.isNullOrBlank(dmsRequest.getSellerMobileNo())) {
										String smsString = "Buyer has signed the document. Please do final submit from - Reprint receipt option under Status menu of Vahan Citizen Portal. MoRTH";
										VahanSMS sms = new VahanSMS();
										String templeteId = ApplicationConfig.SMS_TEMPLATE_AFTER_BUYER_ESIGN;
										sms.sendOTPSms(dmsRequest.getSellerMobileNo(), smsString,
												dmsRequest.getStateCd(), templeteId);
									}
								}
							}

						}
					}
				}
			}
		} else if (dmsRequest.getDse()) {
			Map<Integer, List<String>> purDoc = dmsRequest.getPurDoc();
			boolean isTo = false;
			boolean doubleEign = true;
			String purCd[] = dmsRequest.getPurCd().split(",");
			for (int i = 0; i < purCd.length; i++) {
				if (purCd[i].equals(String.valueOf(ApplicationConfig.PUR_TO))) {
					isTo = true;
					break;
				}
			}
			if (isTo && (dmsRequest.getServiceRgn().equalsIgnoreCase(ApplicationConfig.tOAuction)
					|| (dmsRequest.getServiceRgn().equalsIgnoreCase(ApplicationConfig.tOSuccession)))) {
				doubleEign = false;
			}
			if (doubleEign) {
				for (String purCode : dmsRequest.getPurCd().split(",")) {
					List<String> docLst = purDoc.get(Integer.parseInt(purCode));
					if (docLst != null) {
						for (String doCcatId : docLst) {
							if (document.getCatId().equalsIgnoreCase(doCcatId)) {
								// TODO --Insert data into t1 through api
								DoublesignPendingRecords pendingRecords = new DoublesignPendingRecords();
								pendingRecords.setStateCd(dmsRequest.getStateCd());
								pendingRecords.setApplNo(dmsRequest.getApplNo());
								pendingRecords.setRegnNo(dmsRequest.getRegnNo());
								pendingRecords.setPurCd(purCode);
								pendingRecords.setDocCatid(document.getCatId());

								boolean status = dmsUploadUtil.saveDoublesignPendingRecords(pendingRecords,
										dmsRequest.getSaveDoublesignPendUrl());
								if (status) {
									boolean isTestingEnviroment = Boolean
											.valueOf(new ApplicationConfig(ApplicationConfig.PROP_PAYMENT_MODE)
													.getProperties(ApplicationConfig.PROP_KEY_MODE_ISTESTING));
									if (!isTestingEnviroment) {
										if (!CommonUtils.isNullOrBlank(dmsRequest.getBuyerMobileNo())) {
											String smsString = "Please eSign the document using the option - eSign by Buyer under Status menu of Vahan Citizen Portal. MoRTH";
											VahanSMS sms = new VahanSMS();
											String templeteId = ApplicationConfig.SMS_TEMPLATE_BUYER_ESIGN;
											sms.sendOTPSms(dmsRequest.getBuyerMobileNo(), smsString,
													dmsRequest.getStateCd(), templeteId);
										}
									}

								}

							}
						}
					}
				}
			}

		}
	}

	public DmsFlag prepareFlag(DmsUpload dmsUpload) {
		try {
			DmsFlag dmsFlag = new DmsFlag();

			boolean browseOption = dmsUpload.getFileDoubleSign() == false
					&& ((dmsUpload.getDmsUploadedAlready() == false
							&& dmsDocumentUpload.getDmsRequest().getDocType().equalsIgnoreCase("B"))
							|| dmsDocumentUpload.getDmsRequest().getDocType().equalsIgnoreCase("U")
							|| dmsDocumentUpload.getDmsRequest().getDocType().equalsIgnoreCase("N"));
			dmsFlag.setBrowseOption(browseOption);

			dmsFlag.setSignDocCol(dmsDocumentUpload.getDmsRequest().getEsignFlag());
			dmsFlag.setSignDoc((dmsDocumentUpload.getDmsRequest().getEsignFlag() && dmsUpload.getFileSelect())
					|| dmsUpload.getFileDoubleSign());
			dmsFlag.setDisableSignButton(dmsUpload.getEsigned());
			dmsFlag.setViewSignDocBtn(dmsUpload.getEsigned() && !dmsUpload.getDisableUploadBtn());
			dmsFlag.setUploadDocBtn(dmsUpload.getEsigned()
					|| (dmsUpload.getFileSelect() && !dmsDocumentUpload.getDmsRequest().getEsignFlag()));
			// if (dmsFlag.getUploadDocBtn()) {
			// dmsFlag.setViewDocBtn(dmsFlag.getUploadDocBtn());
			// }
			dmsFlag.setDisableUploadBtn(dmsUpload.getDisableUploadBtn());
			dmsFlag.setViewDocBtn(dmsUpload.getDmsUploaded());
			// dmsFlag.setUploadDocBtn(true); // by ashish
			return dmsFlag;
		} catch (Exception e) {
			LOGGER.error(e.getMessage());
			return null;
		}

	}

	public static void showMessage(String msgContent) {
		RequestContext.getCurrentInstance()
				.showMessageInDialog(new FacesMessage(FacesMessage.SEVERITY_WARN, "Alert", msgContent));
	}

	public void setListOfDoc(String listOfDoc) {
		this.listOfDoc = listOfDoc;
	}

	public DmsDocumentUpload getDmsDocumentUpload() {
		return dmsDocumentUpload;
	}

	public void setDmsDocumentUpload(DmsDocumentUpload dmsDocumentUpload) {
		this.dmsDocumentUpload = dmsDocumentUpload;
	}

	public boolean isDocMerger() {
		return docMerger;
	}

	public void setDocMerger(boolean docMerger) {
		this.docMerger = docMerger;
	}

	public Integer getIndex() {
		return index;
	}

	public void setIndex(Integer index) {
		this.index = index;
	}

	public Integer getSubCatId() {
		return subCatId;
	}

	public void setSubCatId(Integer subCatId) {
		this.subCatId = subCatId;
	}

	public String getResult() {
		return result;
	}

	public void setResult(String result) {
		this.result = result;
	}

	public void setEsignDoc(String esignDoc) {
		this.esignDoc = esignDoc;
	}

	public DmsRequest getDmsRequest() {
		return dmsRequest;
	}

	public void setDmsRequest(DmsRequest dmsRequest) {
		this.dmsRequest = dmsRequest;
	}

	public Boolean getQueryParam() {
		return queryParam;
	}

	public Boolean getEnableConf() {
		return enableConf;
	}

	public void setEnableConf(Boolean enableConf) {
		this.enableConf = enableConf;
	}

	public void setQueryParam(Boolean queryParam) {
		this.queryParam = queryParam;
	}

}
